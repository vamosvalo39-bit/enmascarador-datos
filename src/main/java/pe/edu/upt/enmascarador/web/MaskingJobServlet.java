package pe.edu.upt.enmascarador.web;

import com.google.gson.Gson;
import jakarta.servlet.ServletException;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Pattern;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import pe.edu.upt.enmascarador.config.AppConfig;
import pe.edu.upt.enmascarador.dao.ConnectionManager;
import pe.edu.upt.enmascarador.model.ConnectionProfile;
import pe.edu.upt.enmascarador.model.DbEngine;
import pe.edu.upt.enmascarador.model.JobResult;
import pe.edu.upt.enmascarador.model.MaskingJobConfig;
import pe.edu.upt.enmascarador.model.OrphanCheck;
import pe.edu.upt.enmascarador.model.RowPreview;
import pe.edu.upt.enmascarador.model.Rule;
import pe.edu.upt.enmascarador.model.SchemaInfo;
import pe.edu.upt.enmascarador.model.TableResult;
import pe.edu.upt.enmascarador.model.Technique;
import pe.edu.upt.enmascarador.model.User;
import pe.edu.upt.enmascarador.service.SchemaInspectorService;

/**
 * Simulación Dry Run (CU06 / RF012) y ejecución masiva asíncrona (CU04 / RF013), con consulta de avance y descarga
 * de la BD SQLite generada.
 */
@WebServlet(urlPatterns = {"/dryrun", "/ejecutar", "/trabajo", "/trabajo/estado", "/trabajo/descargar"})
public class MaskingJobServlet extends HttpServlet {

    private static final Logger LOG = LogManager.getLogger(MaskingJobServlet.class);
    private static final Pattern HOST = Pattern.compile("^[A-Za-z0-9]([A-Za-z0-9.-]{0,253})$|^\\[?[0-9a-fA-F:.]+]?$");
    private static final Pattern IDENT = Pattern.compile("^[A-Za-z0-9_$-]{1,64}$");
    private final Gson gson = new Gson();

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws ServletException, IOException {
        switch (req.getServletPath()) {
            case "/dryrun" -> {
                if (prepare(req, resp) != null) {
                    req.setAttribute("dryRunLimit", 20);
                    WebUtil.render(req, resp, "DryRunPreviewView", "dryrun");
                }
            }
            case "/ejecutar" -> {
                if (prepare(req, resp) != null) {
                    req.setAttribute("engines", new DbEngine[] {DbEngine.MYSQL, DbEngine.POSTGRESQL});
                    WebUtil.render(req, resp, "ExecutionView", "ejecutar");
                }
            }
            case "/trabajo" -> showJob(req, resp);
            case "/trabajo/estado" -> jobStatus(req, resp);
            case "/trabajo/descargar" -> download(req, resp);
            default -> resp.sendError(HttpServletResponse.SC_NOT_FOUND);
        }
    }

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws ServletException, IOException {
        switch (req.getServletPath()) {
            case "/dryrun" -> dryRun(req, resp);
            case "/ejecutar" -> execute(req, resp);
            default -> resp.sendError(HttpServletResponse.SC_METHOD_NOT_ALLOWED);
        }
    }

    // ------------------------------------------------------------ comunes

    /**
     * Verifica que exista origen y mapeo válido; deja en la petición los datos para la vista. Devuelve null y
     * redirige si falta algo.
     */
    private MaskingJobConfig prepare(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        HttpSession s = req.getSession();
        ConnectionProfile src = (ConnectionProfile) s.getAttribute(WebUtil.SOURCE);
        SchemaInfo schema = (SchemaInfo) s.getAttribute(WebUtil.SCHEMA);
        if (src == null) {
            WebUtil.flash(req, "info", "Primero configure la base de datos origen.");
            WebUtil.redirect(req, resp, "/conexion");
            return null;
        }
        if (schema == null || s.getAttribute(WebUtil.RULES) == null) {
            WebUtil.flash(req, "info", "Primero revise el mapeo de columnas sensibles.");
            WebUtil.redirect(req, resp, "/esquema");
            return null;
        }
        if (src.getEngine() == DbEngine.SQLITE && !Files.exists(src.getSqliteFile())) {
            WebUtil.redirect(req, resp, "/conexion");
            return null;
        }
        @SuppressWarnings("unchecked")
        Map<String, Rule> sessionRules = (Map<String, Rule>) s.getAttribute(WebUtil.RULES);
        @SuppressWarnings("unchecked")
        List<String> tables = (List<String>) s.getAttribute(WebUtil.TABLES);
        SchemaInspectorService.ValidationResult v = AppContext.get().getSchemaInspector().validate(schema, sessionRules);
        if (!v.isValid()) {
            WebUtil.flash(req, "error", "El mapeo tiene errores que deben corregirse antes de continuar.");
            WebUtil.redirect(req, resp, "/esquema");
            return null;
        }
        MaskingJobConfig cfg = new MaskingJobConfig();
        cfg.setSource(src);
        cfg.setSchema(schema);
        cfg.setTables(new ArrayList<>(tables));
        Map<String, Rule> copy = new LinkedHashMap<>();
        sessionRules.forEach((k, r) -> copy.put(k, new Rule(r.getTable(), r.getColumn(), r.getTechnique(), r.getSource(), r.getReason())));
        cfg.setRules(copy);
        cfg.setUsername(WebUtil.username(req));
        cfg.setProfileName((String) s.getAttribute(WebUtil.PROFILE));

        List<String> ordered = SchemaInspectorService.topologicalOrder(schema, cfg.getTables());
        long rows = 0;
        int masked = 0;
        boolean shuffle = false;
        for (String t : ordered) {
            rows += schema.getTable(t).getRowCount();
            for (var c : schema.getTable(t).getColumns()) {
                Technique tech = cfg.techniqueFor(t, c.getName());
                if (tech.isMasking()) {
                    masked++;
                }
                shuffle |= tech == Technique.SHUFFLE;
            }
        }
        req.setAttribute("config", cfg);
        req.setAttribute("orderedTables", ordered);
        req.setAttribute("totalRows", rows);
        req.setAttribute("maskedColumns", masked);
        req.setAttribute("hasShuffle", shuffle);
        req.setAttribute("warnings", v.getWarnings());
        return cfg;
    }

    // ------------------------------------------------------------ dry run

    private void dryRun(HttpServletRequest req, HttpServletResponse resp) throws ServletException, IOException {
        MaskingJobConfig cfg = prepare(req, resp);
        if (cfg == null) {
            return;
        }
        int limit = Math.max(5, Math.min(100, WebUtil.intParam(req, "limit", 20)));
        cfg.setDryRunLimit(limit);
        long start = System.currentTimeMillis();
        try {
            List<RowPreview> previews = AppContext.get().getMaskingEngine().executeDryRun(cfg);
            long sampled = previews.stream().mapToLong(RowPreview::getSampleSize).sum();
            AppContext.get().getJobManager().recordDryRun(cfg, previews.size(), sampled,
                    (int) req.getAttribute("maskedColumns"), System.currentTimeMillis() - start, null);
            LOG.info("Dry Run de {}: {} tablas, {} filas de muestra", cfg.getUsername(), previews.size(), sampled);
            req.setAttribute("previews", previews);
            req.setAttribute("dryRunLimit", limit);
            req.setAttribute("dryRunMillis", System.currentTimeMillis() - start);
            WebUtil.render(req, resp, "DryRunPreviewView", "dryrun");
        } catch (SQLException e) {
            AppContext.get().getJobManager().recordDryRun(cfg, 0, 0, 0, System.currentTimeMillis() - start, e.getMessage());
            WebUtil.flash(req, "error", "La simulación falló: " + e.getMessage());
            WebUtil.redirect(req, resp, "/dryrun");
        }
    }

    // ---------------------------------------------------------- ejecución

    private void execute(HttpServletRequest req, HttpServletResponse resp) throws ServletException, IOException {
        MaskingJobConfig cfg = prepare(req, resp);
        if (cfg == null) {
            return;
        }
        if (!"si".equals(WebUtil.param(req, "confirm"))) {
            fail(req, resp, "Debe confirmar que los datos enmascarados se escribirán en la BD destino.");
            return;
        }
        ConnectionProfile dest;
        if ("server".equals(WebUtil.param(req, "destType"))) {
            dest = new ConnectionProfile();
            try {
                dest.setEngine(DbEngine.valueOf(WebUtil.param(req, "engine")));
            } catch (IllegalArgumentException e) {
                fail(req, resp, "Seleccione el motor destino.");
                return;
            }
            dest.setHost(WebUtil.param(req, "host"));
            dest.setPort(WebUtil.intParam(req, "port", dest.getEngine().getDefaultPort()));
            dest.setDatabase(WebUtil.param(req, "database"));
            dest.setSchema(WebUtil.param(req, "schema"));
            dest.setUser(WebUtil.param(req, "user"));
            dest.setPassword(req.getParameter("password"));
            dest.setExtraParams(WebUtil.param(req, "extra"));
            if (!HOST.matcher(dest.getHost()).matches() || !IDENT.matcher(dest.getDatabase()).matches()
                    || (!dest.getSchema().isEmpty() && !IDENT.matcher(dest.getSchema()).matches())
                    || dest.getExtraParams().matches(".*[\\s\"'<>].*")) {
                fail(req, resp, "Revise el host, la base de datos, el esquema y los parámetros del destino.");
                return;
            }
            if (dest.identity().equals(cfg.getSource().identity())) {
                fail(req, resp, "La BD destino no puede ser la misma que la BD origen (RN01).");
                return;
            }
            try (var c = ConnectionManager.openDestination(dest)) {
                if (!c.isValid(5)) {
                    throw new SQLException("sin respuesta");
                }
            } catch (SQLException e) {
                fail(req, resp, "No se pudo conectar con la BD destino: " + e.getMessage());
                return;
            }
        } else {
            Path dir = AppConfig.get().getTempDir().resolve("outputs");
            Files.createDirectories(dir);
            String name = "enmascarado_" + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss")) + ".db";
            dest = ConnectionProfile.sqlite(ConnectionProfile.Kind.SQLITE_OUTPUT, dir.resolve(UUID.randomUUID() + ".db"), name);
        }
        cfg.setDestination(dest);
        cfg.setCreateTables(req.getParameter("createTables") != null);
        cfg.setTruncateTables(req.getParameter("truncate") != null);
        cfg.setBatchSize(Math.max(100, Math.min(5000, WebUtil.intParam(req, "batchSize", 1000))));

        JobResult job = AppContext.get().getJobManager().submit(cfg);
        req.getSession().setAttribute(WebUtil.LAST_JOB, job.getJobId());
        LOG.info("{} inició el job {} ({} tablas)", cfg.getUsername(), job.getJobId(), cfg.getTables().size());
        WebUtil.redirect(req, resp, "/trabajo?id=" + job.getJobId());
    }

    private static void fail(HttpServletRequest req, HttpServletResponse resp, String msg) throws IOException {
        WebUtil.flash(req, "error", msg);
        WebUtil.redirect(req, resp, "/ejecutar");
    }

    // ------------------------------------------------------------- avance

    private JobResult ownJob(HttpServletRequest req) {
        JobResult job = AppContext.get().getJobManager().get(WebUtil.param(req, "id"));
        User user = WebUtil.currentUser(req);
        if (job == null || user == null || !job.getUsername().equals(user.getUsername())) {
            return null;
        }
        return job;
    }

    private void showJob(HttpServletRequest req, HttpServletResponse resp) throws ServletException, IOException {
        String id = WebUtil.param(req, "id");
        if (id.isEmpty()) {
            Object last = req.getSession().getAttribute(WebUtil.LAST_JOB);
            if (last != null) {
                WebUtil.redirect(req, resp, "/trabajo?id=" + last);
                return;
            }
        }
        JobResult job = ownJob(req);
        if (job == null) {
            WebUtil.flash(req, "info", "El trabajo no existe o ya expiró. Consulte el historial.");
            WebUtil.redirect(req, resp, "/historial");
            return;
        }
        req.setAttribute("job", job);
        WebUtil.render(req, resp, "JobProgressView", "ejecutar");
    }

    private void jobStatus(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        JobResult job = ownJob(req);
        resp.setContentType("application/json;charset=UTF-8");
        if (job == null) {
            resp.setStatus(HttpServletResponse.SC_NOT_FOUND);
            resp.getWriter().write("{\"error\":\"not found\"}");
            return;
        }
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("state", job.getState().name());
        m.put("stateLabel", job.getState().getLabel());
        m.put("finished", job.isFinished());
        m.put("progress", job.getProgressPercent());
        m.put("currentTable", job.getCurrentTable());
        m.put("rowsDone", job.getRowsDone());
        m.put("rowsTotal", job.getRowsTotal());
        m.put("durationMs", job.getDurationMillis());
        m.put("rowsPerMinute", job.getRowsPerMinute());
        m.put("error", job.getErrorMessage());
        m.put("executionId", job.getExecutionId());
        m.put("hasOutput", job.getOutputFile() != null && job.getState() == JobResult.State.COMPLETADO);
        m.put("totalOrphans", job.getTotalOrphans());
        List<String> log = job.getLogLines();
        m.put("log", log.subList(Math.max(0, log.size() - 300), log.size()));
        List<Map<String, Object>> tables = new ArrayList<>();
        for (TableResult t : job.getTableResultList()) {
            Map<String, Object> tm = new LinkedHashMap<>();
            tm.put("table", t.getTable());
            tm.put("rows", t.getRows());
            tm.put("status", t.getStatus());
            tm.put("millis", t.getMillis());
            tm.put("columns", t.getColumnsSummary());
            tables.add(tm);
        }
        m.put("tables", tables);
        List<Map<String, Object>> orphans = new ArrayList<>();
        for (OrphanCheck o : job.getOrphanChecks()) {
            orphans.add(Map.of("fk", o.foreignKey(), "orphans", o.orphans()));
        }
        m.put("orphans", orphans);
        resp.getWriter().write(gson.toJson(m));
    }

    private void download(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        JobResult job = ownJob(req);
        if (job == null || job.getOutputFile() == null || job.getState() != JobResult.State.COMPLETADO
                || !Files.exists(job.getOutputFile())) {
            resp.sendError(HttpServletResponse.SC_NOT_FOUND, "Archivo no disponible");
            return;
        }
        String name = job.getDestinationDescription().replaceAll(".*: ", "").replaceAll("[^A-Za-z0-9_.-]", "_");
        resp.setContentType("application/vnd.sqlite3");
        resp.setHeader("Content-Disposition", "attachment; filename=\"" + name + "\"");
        resp.setContentLengthLong(Files.size(job.getOutputFile()));
        Files.copy(job.getOutputFile(), resp.getOutputStream());
    }
}
