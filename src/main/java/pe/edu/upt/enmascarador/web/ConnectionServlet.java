package pe.edu.upt.enmascarador.web;

import jakarta.servlet.ServletException;
import jakarta.servlet.annotation.MultipartConfig;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import jakarta.servlet.http.Part;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.Arrays;
import java.util.Locale;
import java.util.UUID;
import java.util.regex.Pattern;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import pe.edu.upt.enmascarador.config.AppConfig;
import pe.edu.upt.enmascarador.dao.ConnectionManager;
import pe.edu.upt.enmascarador.model.ConnectionProfile;
import pe.edu.upt.enmascarador.model.DbEngine;
import pe.edu.upt.enmascarador.service.JobManager;

/**
 * Configuración de la BD origen (RF003 / RF004): BD demo, archivo SQLite subido o servidor MySQL/PostgreSQL.
 * Las credenciales se guardan solo en la sesión del usuario.
 */
@WebServlet("/conexion")
@MultipartConfig(maxFileSize = 200L * 1024 * 1024, maxRequestSize = 210L * 1024 * 1024, fileSizeThreshold = 1024 * 1024)
public class ConnectionServlet extends HttpServlet {

    private static final Logger LOG = LogManager.getLogger(ConnectionServlet.class);
    private static final Pattern HOST = Pattern.compile("^[A-Za-z0-9]([A-Za-z0-9.-]{0,253})$|^\\[?[0-9a-fA-F:.]+]?$");
    private static final Pattern IDENT = Pattern.compile("^[A-Za-z0-9_$-]{1,64}$");
    private static final byte[] SQLITE_HEADER = "SQLite format 3\0".getBytes(StandardCharsets.US_ASCII);

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws ServletException, IOException {
        HttpSession s = req.getSession();
        ConnectionProfile src = (ConnectionProfile) s.getAttribute(WebUtil.SOURCE);
        if (src != null && src.getEngine() == DbEngine.SQLITE && !Files.exists(src.getSqliteFile())) {
            s.removeAttribute(WebUtil.SOURCE);
            WebUtil.resetWorkspace(s);
            WebUtil.flash(req, "info", "El archivo SQLite subido ya fue eliminado del servidor (RN06). Súbalo de nuevo si lo necesita.");
        }
        req.setAttribute("engines", DbEngine.values());
        req.setAttribute("maxUploadMb", AppConfig.get().getMaxUploadBytes() / (1024 * 1024));
        WebUtil.render(req, resp, "ConnectionConfigView", "conexion");
    }

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws ServletException, IOException {
        String action = WebUtil.param(req, "action");
        switch (action) {
            case "demo" -> useDemo(req, resp);
            case "upload" -> upload(req, resp);
            case "server", "test" -> server(req, resp, "server".equals(action));
            case "clear" -> {
                clearSource(req.getSession());
                WebUtil.flash(req, "ok", "Conexión origen eliminada de la sesión.");
                WebUtil.redirect(req, resp, "/conexion");
            }
            default -> WebUtil.redirect(req, resp, "/conexion");
        }
    }

    private void useDemo(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        ConnectionProfile p = ConnectionProfile.sqlite(ConnectionProfile.Kind.DEMO, AppConfig.get().getDemoDatabasePath(),
                "finantech_demo.db");
        setSource(req, p);
        WebUtil.flash(req, "ok", "Origen configurado: BD demo FinanTech (SQLite, solo lectura). Revise ahora el mapeo de columnas.");
        WebUtil.redirect(req, resp, "/esquema");
    }

    private void upload(HttpServletRequest req, HttpServletResponse resp) throws IOException, ServletException {
        Part part = req.getPart("archivo");
        if (part == null || part.getSize() == 0) {
            fail(req, resp, "Seleccione un archivo .db o .sqlite.");
            return;
        }
        String name = Path.of(part.getSubmittedFileName() == null ? "archivo" : part.getSubmittedFileName()).getFileName().toString();
        String lower = name.toLowerCase(Locale.ROOT);
        if (!(lower.endsWith(".db") || lower.endsWith(".sqlite") || lower.endsWith(".sqlite3"))) {
            fail(req, resp, "Extensión no permitida. Solo se aceptan archivos .db, .sqlite o .sqlite3.");
            return;
        }
        long max = AppConfig.get().getMaxUploadBytes();
        if (part.getSize() > max) {
            fail(req, resp, "El archivo supera el máximo permitido de " + (max / (1024 * 1024)) + " MB.");
            return;
        }
        Path dir = AppConfig.get().getTempDir().resolve("uploads");
        Files.createDirectories(dir);
        Path target = dir.resolve(UUID.randomUUID() + ".db");
        try (InputStream in = part.getInputStream()) {
            Files.copy(in, target, StandardCopyOption.REPLACE_EXISTING);
        }
        part.delete();
        String problem = validateSqlite(target);
        if (problem != null) {
            JobManager.deleteQuietly(target);
            fail(req, resp, problem);
            return;
        }
        setSource(req, ConnectionProfile.sqlite(ConnectionProfile.Kind.UPLOAD, target, name));
        LOG.info("{} subió un archivo SQLite de {} bytes", WebUtil.username(req), Files.size(target));
        WebUtil.flash(req, "ok", "Archivo «" + name + "» validado. Se eliminará del servidor al terminar la ejecución o al cerrar sesión (RN06).");
        WebUtil.redirect(req, resp, "/esquema");
    }

    /** Valida la cabecera del archivo y ejecuta PRAGMA quick_check. Devuelve el problema o null si es válido. */
    private static String validateSqlite(Path file) {
        try (InputStream in = Files.newInputStream(file)) {
            byte[] header = in.readNBytes(16);
            if (!Arrays.equals(header, SQLITE_HEADER)) {
                return "El archivo no es una base de datos SQLite válida.";
            }
        } catch (IOException e) {
            return "No se pudo leer el archivo subido.";
        }
        try (Connection c = ConnectionManager.openSource(ConnectionProfile.sqlite(ConnectionProfile.Kind.UPLOAD, file, "check"));
                Statement st = c.createStatement();
                ResultSet rs = st.executeQuery("PRAGMA quick_check")) {
            if (!rs.next() || !"ok".equalsIgnoreCase(rs.getString(1))) {
                return "La verificación de integridad de SQLite falló: el archivo está dañado.";
            }
        } catch (SQLException e) {
            return "No se pudo abrir el archivo SQLite: " + e.getMessage();
        }
        return null;
    }

    private void server(HttpServletRequest req, HttpServletResponse resp, boolean save) throws IOException {
        ConnectionProfile p = new ConnectionProfile();
        try {
            p.setEngine(DbEngine.valueOf(WebUtil.param(req, "engine")));
        } catch (IllegalArgumentException e) {
            fail(req, resp, "Seleccione un motor válido.");
            return;
        }
        if (p.getEngine() == DbEngine.SQLITE) {
            fail(req, resp, "Para SQLite use la BD demo o suba el archivo.");
            return;
        }
        p.setHost(WebUtil.param(req, "host"));
        p.setPort(WebUtil.intParam(req, "port", p.getEngine().getDefaultPort()));
        p.setDatabase(WebUtil.param(req, "database"));
        p.setSchema(WebUtil.param(req, "schema"));
        p.setUser(WebUtil.param(req, "user"));
        p.setPassword(req.getParameter("password"));
        p.setExtraParams(WebUtil.param(req, "extra"));
        if (!HOST.matcher(p.getHost()).matches()) {
            fail(req, resp, "Host inválido.");
            return;
        }
        if (p.getPort() < 1 || p.getPort() > 65535) {
            fail(req, resp, "Puerto inválido.");
            return;
        }
        if (!IDENT.matcher(p.getDatabase()).matches() || (!p.getSchema().isEmpty() && !IDENT.matcher(p.getSchema()).matches())) {
            fail(req, resp, "Nombre de base de datos o esquema inválido (solo letras, números, _ y -).");
            return;
        }
        if (p.getExtraParams().matches(".*[\\s\"'<>].*")) {
            fail(req, resp, "Los parámetros adicionales no pueden contener espacios ni comillas.");
            return;
        }
        try {
            String version = ConnectionManager.test(p);
            if (save) {
                setSource(req, p);
                WebUtil.flash(req, "ok", "Conexión exitosa con " + version + ". Origen configurado en modo solo lectura.");
                WebUtil.redirect(req, resp, "/esquema");
            } else {
                WebUtil.flash(req, "ok", "Prueba de conexión exitosa: " + version + ".");
                WebUtil.redirect(req, resp, "/conexion");
            }
        } catch (SQLException e) {
            LOG.warn("Prueba de conexión fallida ({}): {}", p.describe(), e.getMessage());
            fail(req, resp, "No se pudo conectar: " + e.getMessage());
        }
    }

    private static void setSource(HttpServletRequest req, ConnectionProfile p) {
        HttpSession s = req.getSession();
        clearSource(s);
        s.setAttribute(WebUtil.SOURCE, p);
    }

    private static void clearSource(HttpSession s) {
        Object old = s.getAttribute(WebUtil.SOURCE);
        if (old instanceof ConnectionProfile p && p.getKind() == ConnectionProfile.Kind.UPLOAD) {
            JobManager.deleteQuietly(p.getSqliteFile());
        }
        s.removeAttribute(WebUtil.SOURCE);
        WebUtil.resetWorkspace(s);
    }

    private static void fail(HttpServletRequest req, HttpServletResponse resp, String msg) throws IOException {
        WebUtil.flash(req, "error", msg);
        WebUtil.redirect(req, resp, "/conexion");
    }
}
