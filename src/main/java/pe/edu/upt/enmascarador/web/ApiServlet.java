package pe.edu.upt.enmascarador.web;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import jakarta.servlet.ServletException;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import pe.edu.upt.enmascarador.config.AppConfig;
import pe.edu.upt.enmascarador.dao.ConnectionManager;
import pe.edu.upt.enmascarador.dao.SourceDatabaseReaderDAO;
import pe.edu.upt.enmascarador.model.ColumnInfo;
import pe.edu.upt.enmascarador.model.ConnectionProfile;
import pe.edu.upt.enmascarador.model.ExecutionRecord;
import pe.edu.upt.enmascarador.model.JobResult;
import pe.edu.upt.enmascarador.model.MaskingJobConfig;
import pe.edu.upt.enmascarador.model.MaskingProfile;
import pe.edu.upt.enmascarador.model.RoleEnum;
import pe.edu.upt.enmascarador.model.RowPreview;
import pe.edu.upt.enmascarador.model.Rule;
import pe.edu.upt.enmascarador.model.SchemaInfo;
import pe.edu.upt.enmascarador.model.TableInfo;
import pe.edu.upt.enmascarador.model.Technique;
import pe.edu.upt.enmascarador.model.User;
import pe.edu.upt.enmascarador.service.SchemaInspectorService;
import pe.edu.upt.enmascarador.service.UsageService;
import pe.edu.upt.enmascarador.support.TelemetryService;

/**
 * API REST v1 para integraciones (extensión de Visual Studio Code, CLI y agentes de IA).
 *
 * <p>Autenticación: token personal en {@code Authorization: Bearer enm_…} (se crea en «Mi cuenta»). La API actúa con el
 * rol del dueño del token y respeta las mismas reglas que la web (RN08: solo el Administrador ejecuta el enmascaramiento
 * definitivo). Las bases SQLite se envían en el cuerpo de la petición ({@code application/octet-stream}) y se borran del
 * servidor al terminar (RN06).
 *
 * <pre>
 * GET  /api/v1/salud                 estado del servicio (sin token)
 * GET  /api/v1/yo                    usuario del token, rol y permisos
 * GET  /api/v1/perfiles              perfiles de enmascaramiento
 * GET  /api/v1/ejecuciones?limite=20 historial                       (Administrador, Auditor)
 * GET  /api/v1/uso?dias=30           estadísticas de utilización      (Administrador, Auditor)
 * GET  /api/v1/telemetria            métricas en vivo                 (Administrador, Auditor)
 * POST /api/v1/sqlite/analizar       columnas sensibles detectadas    (Administrador, Desarrollador)
 * POST /api/v1/sqlite/dryrun         simulación Antes / Después       (Administrador, Desarrollador)
 * POST /api/v1/sqlite/enmascarar     devuelve la BD SQLite enmascarada (Administrador)
 * </pre>
 */
@WebServlet("/api/v1/*")
public class ApiServlet extends HttpServlet {

    /** Atributo de la petición con el usuario autenticado por token (lo pone {@link SecurityFilter}). */
    public static final String API_USER = "apiUser";

    private static final Logger LOG = LogManager.getLogger(ApiServlet.class);
    private static final Gson GSON = new GsonBuilder().disableHtmlEscaping().serializeNulls().create();
    private static final RoleEnum[] READERS = {RoleEnum.ADMIN, RoleEnum.AUDITOR};
    private static final RoleEnum[] MASKERS = {RoleEnum.ADMIN, RoleEnum.DEVELOPER};

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws ServletException, IOException {
        String route = route(req);
        if ("/salud".equals(route)) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("estado", "ok");
            m.put("aplicacion", "Enmascarador de Datos en BD");
            m.put("version", version());
            json(resp, 200, m);
            return;
        }
        User user = (User) req.getAttribute(API_USER);
        try {
            switch (route) {
                case "/yo" -> json(resp, 200, me(user));
                case "/perfiles" -> json(resp, 200, profiles());
                case "/ejecuciones" -> {
                    if (allowed(resp, user, READERS)) {
                        json(resp, 200, executions(WebUtil.intParam(req, "limite", 20)));
                    }
                }
                case "/uso" -> {
                    if (allowed(resp, user, READERS)) {
                        json(resp, 200, AppContext.get().getUsageService().stats(WebUtil.intParam(req, "dias", UsageService.DEFAULT_DAYS)));
                    }
                }
                case "/telemetria" -> {
                    if (allowed(resp, user, READERS)) {
                        json(resp, 200, TelemetryService.get().snapshot());
                    }
                }
                default -> error(resp, 404, "Ruta no encontrada: " + route);
            }
        } catch (SQLException e) {
            LOG.error("Error de la API en {}", route, e);
            error(resp, 500, "Error al consultar la BD interna: " + e.getMessage());
        }
    }

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws ServletException, IOException {
        String route = route(req);
        User user = (User) req.getAttribute(API_USER);
        switch (route) {
            case "/sqlite/analizar", "/sqlite/dryrun" -> {
                if (allowed(resp, user, MASKERS)) {
                    sqlite(req, resp, user, route);
                }
            }
            case "/sqlite/enmascarar" -> {
                if (allowed(resp, user, new RoleEnum[] {RoleEnum.ADMIN})) {
                    sqlite(req, resp, user, route);
                }
            }
            default -> error(resp, 404, "Ruta no encontrada: " + route);
        }
    }

    // ------------------------------------------------------------ consultas

    private static Map<String, Object> me(User user) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("usuario", user.getUsername());
        m.put("nombre", user.getFullName());
        m.put("rol", user.getRole().name());
        m.put("rolNombre", user.getRole().getLabel());
        m.put("puedeAnalizar", user.hasRole(MASKERS));
        m.put("puedeEnmascarar", user.hasRole(RoleEnum.ADMIN));
        m.put("puedeVerHistorial", user.hasRole(READERS));
        return m;
    }

    private static List<Map<String, Object>> profiles() throws SQLException {
        List<Map<String, Object>> out = new ArrayList<>();
        for (MaskingProfile p : AppContext.get().getProfileDao().findAll()) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("codigo", p.getCode());
            m.put("nombre", p.getName());
            m.put("descripcion", p.getDescription());
            out.add(m);
        }
        return out;
    }

    private static List<Map<String, Object>> executions(int limit) throws SQLException {
        List<Map<String, Object>> out = new ArrayList<>();
        for (ExecutionRecord e : AppContext.get().getAuditDao().search(null, null, null, Math.max(1, Math.min(limit, 200)))) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", e.getId());
            m.put("inicio", e.getStartedAt());
            m.put("usuario", e.getUsername());
            m.put("modo", e.getMode());
            m.put("estado", e.getStatus());
            m.put("origen", e.getSource());
            m.put("perfil", e.getProfile());
            m.put("tablas", e.getTables());
            m.put("filas", e.getRows());
            m.put("columnasEnmascaradas", e.getMaskedColumns());
            m.put("huerfanos", e.getOrphans());
            m.put("duracionMs", e.getDurationMillis());
            m.put("filasPorMinuto", e.getRowsPerMinute());
            m.put("mensaje", e.getMessage());
            out.add(m);
        }
        return out;
    }

    // ------------------------------------------------------------ SQLite

    private void sqlite(HttpServletRequest req, HttpServletResponse resp, User user, String route) throws IOException {
        Path upload;
        try {
            upload = receiveSqlite(req);
        } catch (IllegalArgumentException e) {
            error(resp, 400, e.getMessage());
            return;
        }
        String fileName = fileName(req);
        ConnectionProfile source = ConnectionProfile.sqlite(ConnectionProfile.Kind.UPLOAD, upload, fileName);
        boolean handedToJob = false;
        try {
            MaskingProfile profile = null;
            String code = WebUtil.param(req, "perfil");
            if (!code.isEmpty()) {
                profile = AppContext.get().getProfileDao().findByCode(code);
                if (profile == null) {
                    error(resp, 400, "Perfil desconocido: " + code + ". Use GET /api/v1/perfiles.");
                    return;
                }
            }
            MaskingJobConfig cfg = new MaskingJobConfig();
            cfg.setSource(source);
            cfg.setUsername(user.getUsername());
            cfg.setProfileName(profile == null ? "Detección automática" : profile.getName());
            SchemaInspectorService.ValidationResult validation;
            try (Connection c = ConnectionManager.openSource(source)) {
                SchemaInspectorService inspector = AppContext.get().getSchemaInspector();
                SchemaInfo schema = inspector.inspect(c, source.getEngine());
                Map<String, Rule> rules = inspector.suggestRules(schema, new SourceDatabaseReaderDAO(c, source.getEngine()), profile);
                validation = inspector.validate(schema, rules);
                cfg.setSchema(schema);
                cfg.setRules(rules);
                cfg.setTables(new ArrayList<>(schema.getTables().keySet()));
            }
            switch (route) {
                case "/sqlite/analizar" -> json(resp, 200, analysis(fileName, cfg, validation));
                case "/sqlite/dryrun" -> dryRun(req, resp, cfg, validation);
                default -> {
                    if (!validation.isValid()) {
                        error(resp, 422, "Las reglas no son válidas: " + String.join(" | ", validation.getErrors()));
                        return;
                    }
                    handedToJob = true;
                    execute(resp, cfg, fileName);
                }
            }
        } catch (SQLException e) {
            LOG.warn("La API no pudo procesar la BD SQLite de {}: {}", user.getUsername(), e.getMessage());
            error(resp, 422, "No se pudo procesar la BD SQLite: " + e.getMessage());
        } finally {
            if (!handedToJob) {
                Files.deleteIfExists(upload);
            }
        }
    }

    /** Guarda el cuerpo de la petición como archivo temporal y valida que sea una BD SQLite íntegra. */
    private static Path receiveSqlite(HttpServletRequest req) throws IOException {
        long max = AppConfig.get().getMaxUploadBytes();
        if (req.getContentLengthLong() > max) {
            throw new IllegalArgumentException("El archivo supera el máximo de " + max / (1024 * 1024) + " MB.");
        }
        Path dir = AppConfig.get().getTempDir().resolve("uploads");
        Files.createDirectories(dir);
        Path target = dir.resolve("api-" + UUID.randomUUID() + ".db");
        try (InputStream in = req.getInputStream(); OutputStream out = Files.newOutputStream(target)) {
            byte[] buf = new byte[64 * 1024];
            long total = 0;
            int n;
            while ((n = in.read(buf)) > 0) {
                total += n;
                if (total > max) {
                    throw new IllegalArgumentException("El archivo supera el máximo de " + max / (1024 * 1024) + " MB.");
                }
                out.write(buf, 0, n);
            }
            if (total == 0) {
                throw new IllegalArgumentException("Envíe el archivo SQLite en el cuerpo de la petición (application/octet-stream).");
            }
        } catch (IllegalArgumentException e) {
            Files.deleteIfExists(target);
            throw e;
        }
        String problem = ConnectionServlet.validateSqlite(target);
        if (problem != null) {
            Files.deleteIfExists(target);
            throw new IllegalArgumentException(problem);
        }
        return target;
    }

    private static Map<String, Object> analysis(String fileName, MaskingJobConfig cfg, SchemaInspectorService.ValidationResult validation) {
        List<Map<String, Object>> tables = new ArrayList<>();
        int columns = 0;
        int sensitive = 0;
        for (TableInfo t : cfg.getSchema().getTableList()) {
            List<Map<String, Object>> cols = new ArrayList<>();
            for (ColumnInfo c : t.getColumns()) {
                Rule r = cfg.getRules().get(Rule.key(t.getName(), c.getName()));
                Technique tech = r.getTechnique();
                Map<String, Object> m = new LinkedHashMap<>();
                m.put("nombre", c.getName());
                m.put("tipo", c.getTypeLabel());
                m.put("sensible", tech.isMasking());
                m.put("tecnica", tech.name());
                m.put("tecnicaNombre", tech.getFullLabel());
                m.put("familia", tech.getFamily().getLabel());
                m.put("origen", r.getSource().getLabel());
                m.put("motivo", r.getReason());
                cols.add(m);
                columns++;
                if (tech.isMasking()) {
                    sensitive++;
                }
            }
            Map<String, Object> tm = new LinkedHashMap<>();
            tm.put("nombre", t.getName());
            tm.put("filas", t.getRowCount());
            tm.put("columnas", cols);
            tables.add(tm);
        }
        Map<String, Object> summary = new LinkedHashMap<>();
        summary.put("tablas", tables.size());
        summary.put("columnas", columns);
        summary.put("sensibles", sensitive);
        summary.put("filas", cfg.getSchema().getTotalRows());
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("archivo", fileName);
        m.put("perfil", cfg.getProfileName());
        m.put("resumen", summary);
        m.put("tablas", tables);
        m.put("avisos", validation.getInfos());
        m.put("errores", validation.getErrors());
        return m;
    }

    private static void dryRun(HttpServletRequest req, HttpServletResponse resp, MaskingJobConfig cfg,
            SchemaInspectorService.ValidationResult validation) throws IOException, SQLException {
        int limit = Math.max(5, Math.min(100, WebUtil.intParam(req, "limite", 10)));
        cfg.setDryRunLimit(limit);
        long start = System.currentTimeMillis();
        List<RowPreview> previews = AppContext.get().getMaskingEngine().executeDryRun(cfg);
        long sampled = previews.stream().mapToLong(RowPreview::getSampleSize).sum();
        int masked = (int) cfg.getRules().values().stream().filter(r -> r.getTechnique().isMasking()).count();
        AppContext.get().getJobManager().recordDryRun(cfg, previews.size(), sampled, masked, System.currentTimeMillis() - start, null);
        List<Map<String, Object>> tables = new ArrayList<>();
        for (RowPreview p : previews) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("nombre", p.getTable());
            m.put("filasTotales", p.getTotalRows());
            m.put("columnas", p.getColumns());
            m.put("tecnicas", p.getTechniques());
            m.put("original", p.getOriginalRows());
            m.put("enmascarado", p.getMaskedRows());
            m.put("notas", p.getNotes());
            tables.add(m);
        }
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("perfil", cfg.getProfileName());
        out.put("muestraPorTabla", limit);
        out.put("duracionMs", System.currentTimeMillis() - start);
        out.put("errores", validation.getErrors());
        out.put("tablas", tables);
        json(resp, 200, out);
    }

    /** Ejecución definitiva: devuelve el archivo SQLite enmascarado y el resumen en cabeceras X-Enmascarador-*. */
    private static void execute(HttpServletResponse resp, MaskingJobConfig cfg, String fileName) throws IOException {
        Path dir = AppConfig.get().getTempDir().resolve("outputs");
        Files.createDirectories(dir);
        String outName = fileName.replaceAll("(?i)\\.(db|sqlite3?|db3)$", "") + "_enmascarado.db";
        cfg.setDestination(ConnectionProfile.sqlite(ConnectionProfile.Kind.SQLITE_OUTPUT, dir.resolve(UUID.randomUUID() + ".db"), outName));
        cfg.setCreateTables(true);
        cfg.setBatchSize(1000);
        JobResult job = AppContext.get().getJobManager().runNow(cfg);
        if (job.getState() != JobResult.State.COMPLETADO || job.getOutputFile() == null) {
            error(resp, 422, "El enmascaramiento falló: " + job.getErrorMessage());
            return;
        }
        Path out = job.getOutputFile();
        try {
            resp.setStatus(200);
            resp.setContentType("application/vnd.sqlite3");
            resp.setHeader("Content-Disposition", "attachment; filename=\"" + outName.replace("\"", "") + "\"");
            resp.setHeader("X-Enmascarador-Ejecucion", String.valueOf(job.getExecutionId()));
            resp.setHeader("X-Enmascarador-Filas", String.valueOf(job.getRowsDone()));
            resp.setHeader("X-Enmascarador-Columnas", String.valueOf(job.getMaskedColumnCount()));
            resp.setHeader("X-Enmascarador-Huerfanos", String.valueOf(job.getTotalOrphans()));
            resp.setHeader("X-Enmascarador-Duracion-Ms", String.valueOf(job.getDurationMillis()));
            resp.setHeader("X-Enmascarador-Filas-Por-Minuto", String.valueOf(job.getRowsPerMinute()));
            resp.setContentLengthLong(Files.size(out));
            Files.copy(out, resp.getOutputStream());
            LOG.info("API: {} enmascaró {} ({} filas, {} huérfanos)", cfg.getUsername(), fileName, job.getRowsDone(), job.getTotalOrphans());
        } finally {
            Files.deleteIfExists(out);
        }
    }

    // ------------------------------------------------------------ utilidades

    private static String route(HttpServletRequest req) {
        String p = req.getPathInfo();
        return p == null ? "/" : p.toLowerCase(Locale.ROOT);
    }

    private static String fileName(HttpServletRequest req) {
        String name = req.getHeader("X-Nombre-Archivo");
        if (name == null || name.isBlank()) {
            name = WebUtil.param(req, "nombre");
        }
        name = name == null ? "" : name;
        name = name.substring(Math.max(name.lastIndexOf('/'), name.lastIndexOf('\\')) + 1).replaceAll("[^\\w.\\- ]", "_");
        return name.isBlank() ? "base.db" : name;
    }

    private static boolean allowed(HttpServletResponse resp, User user, RoleEnum[] roles) throws IOException {
        if (user.hasRole(roles)) {
            return true;
        }
        error(resp, 403, "Su rol (" + user.getRole().getLabel() + ") no tiene permiso para esta operación.");
        return false;
    }

    private static String version() {
        String v = ApiServlet.class.getPackage().getImplementationVersion();
        return v == null ? "1.0.0" : v;
    }

    static void json(HttpServletResponse resp, int status, Object body) throws IOException {
        resp.setStatus(status);
        resp.setContentType("application/json;charset=UTF-8");
        resp.getWriter().write(GSON.toJson(body));
    }

    /** Respuesta de error en JSON: {@code {"error": "..."}}. */
    static void error(HttpServletResponse resp, int status, String message) throws IOException {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("error", message);
        m.put("estado", status);
        json(resp, status, m);
    }
}
