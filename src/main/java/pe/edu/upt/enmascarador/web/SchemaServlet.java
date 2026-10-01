package pe.edu.upt.enmascarador.web;

import jakarta.servlet.ServletException;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import java.io.IOException;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import pe.edu.upt.enmascarador.dao.ConnectionManager;
import pe.edu.upt.enmascarador.dao.SourceDatabaseReaderDAO;
import pe.edu.upt.enmascarador.model.ColumnInfo;
import pe.edu.upt.enmascarador.model.ConnectionProfile;
import pe.edu.upt.enmascarador.model.MaskingProfile;
import pe.edu.upt.enmascarador.model.Rule;
import pe.edu.upt.enmascarador.model.SchemaInfo;
import pe.edu.upt.enmascarador.model.TableInfo;
import pe.edu.upt.enmascarador.model.Technique;
import pe.edu.upt.enmascarador.service.SchemaInspectorService;

/** Inspección del esquema y mapeo de columnas sensibles (CU03 / RF005 / RF006). */
@WebServlet("/esquema")
public class SchemaServlet extends HttpServlet {

    private static final Logger LOG = LogManager.getLogger(SchemaServlet.class);

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws ServletException, IOException {
        HttpSession s = req.getSession();
        ConnectionProfile src = (ConnectionProfile) s.getAttribute(WebUtil.SOURCE);
        if (src == null) {
            WebUtil.flash(req, "info", "Primero configure la base de datos origen.");
            WebUtil.redirect(req, resp, "/conexion");
            return;
        }
        SchemaInfo schema = (SchemaInfo) s.getAttribute(WebUtil.SCHEMA);
        if (schema == null) {
            try {
                inspect(s, src, null);
                schema = (SchemaInfo) s.getAttribute(WebUtil.SCHEMA);
            } catch (SQLException e) {
                LOG.warn("Inspección fallida: {}", e.getMessage());
                WebUtil.flash(req, "error", "No se pudo inspeccionar el esquema: " + e.getMessage());
                WebUtil.redirect(req, resp, "/conexion");
                return;
            }
        }
        @SuppressWarnings("unchecked")
        Map<String, Rule> rules = (Map<String, Rule>) s.getAttribute(WebUtil.RULES);
        SchemaInspectorService.ValidationResult validation = AppContext.get().getSchemaInspector().validate(schema, rules);
        try {
            req.setAttribute("profiles", AppContext.get().getProfileDao().findAll());
        } catch (SQLException e) {
            throw new ServletException(e);
        }
        req.setAttribute("schema", schema);
        req.setAttribute("rules", rules);
        req.setAttribute("selectedTables", s.getAttribute(WebUtil.TABLES));
        req.setAttribute("appliedProfile", s.getAttribute(WebUtil.PROFILE));
        req.setAttribute("techniques", Technique.values());
        req.setAttribute("families", Technique.Family.values());
        req.setAttribute("validation", validation);
        req.setAttribute("maskedCount", rules.values().stream().filter(r -> r.getTechnique().isMasking()).count());
        WebUtil.render(req, resp, "SchemaMappingView", "esquema");
    }

    private void inspect(HttpSession s, ConnectionProfile src, MaskingProfile profile) throws SQLException {
        SchemaInspectorService inspector = AppContext.get().getSchemaInspector();
        try (Connection c = ConnectionManager.openSource(src)) {
            SchemaInfo schema = inspector.inspect(c, src.getEngine());
            Map<String, Rule> rules = inspector.suggestRules(schema, new SourceDatabaseReaderDAO(c, src.getEngine()), profile);
            s.setAttribute(WebUtil.SCHEMA, schema);
            s.setAttribute(WebUtil.RULES, rules);
            s.setAttribute(WebUtil.TABLES, new ArrayList<>(schema.getTables().keySet()));
            if (profile == null) {
                s.removeAttribute(WebUtil.PROFILE);
            } else {
                s.setAttribute(WebUtil.PROFILE, profile.getName());
            }
        }
    }

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws ServletException, IOException {
        HttpSession s = req.getSession();
        ConnectionProfile src = (ConnectionProfile) s.getAttribute(WebUtil.SOURCE);
        SchemaInfo schema = (SchemaInfo) s.getAttribute(WebUtil.SCHEMA);
        if (src == null || schema == null) {
            WebUtil.redirect(req, resp, "/conexion");
            return;
        }
        String action = WebUtil.param(req, "action");
        try {
            switch (action) {
                case "profile" -> {
                    String code = WebUtil.param(req, "profile");
                    MaskingProfile profile = code.isEmpty() ? null : AppContext.get().getProfileDao().findByCode(code);
                    inspect(s, src, profile);
                    WebUtil.flash(req, "ok", profile == null
                            ? "Se restauraron las sugerencias de la detección automática."
                            : "Perfil «" + profile.getName() + "» aplicado. Revise las técnicas sugeridas.");
                }
                case "reinspect" -> {
                    inspect(s, src, null);
                    WebUtil.flash(req, "ok", "Esquema inspeccionado nuevamente.");
                }
                default -> {
                    if (save(req, s, schema) && "dryrun".equals(WebUtil.param(req, "next"))) {
                        WebUtil.redirect(req, resp, "/dryrun");
                        return;
                    }
                }
            }
        } catch (SQLException e) {
            WebUtil.flash(req, "error", "Error al leer el esquema: " + e.getMessage());
        }
        WebUtil.redirect(req, resp, "/esquema");
    }

    /** Guarda la matriz de transformación editada por el usuario y la valida (RN03 / RN04 / FK). */
    private boolean save(HttpServletRequest req, HttpSession s, SchemaInfo schema) {
        @SuppressWarnings("unchecked")
        Map<String, Rule> rules = (Map<String, Rule>) s.getAttribute(WebUtil.RULES);
        Map<String, Rule> updated = new LinkedHashMap<>(rules);
        List<TableInfo> tables = schema.getTableList();
        List<String> selected = new ArrayList<>();
        String[] checked = req.getParameterValues("tabla");
        List<String> checkedList = checked == null ? List.of() : Arrays.asList(checked);
        for (int i = 0; i < tables.size(); i++) {
            TableInfo t = tables.get(i);
            if (checkedList.contains(String.valueOf(i))) {
                selected.add(t.getName());
            }
            for (int j = 0; j < t.getColumns().size(); j++) {
                ColumnInfo c = t.getColumns().get(j);
                String value = req.getParameter("r_" + i + "_" + j);
                if (value == null) {
                    continue;
                }
                Technique tech = Technique.parse(value);
                Rule r = updated.get(Rule.key(t.getName(), c.getName()));
                if (r != null && r.getTechnique() != tech) {
                    r.setTechnique(tech);
                    r.setSource(Rule.Source.MANUAL);
                    r.setReason("Asignada por " + WebUtil.username(req));
                }
            }
        }
        if (selected.isEmpty()) {
            WebUtil.flash(req, "error", "Seleccione al menos una tabla para enmascarar.");
            return false;
        }
        SchemaInspectorService.ValidationResult v = AppContext.get().getSchemaInspector().validate(schema, updated);
        s.setAttribute(WebUtil.RULES, updated);
        s.setAttribute(WebUtil.TABLES, selected);
        for (String info : v.getInfos()) {
            WebUtil.flash(req, "info", info);
        }
        if (v.isValid()) {
            WebUtil.flash(req, "ok", "Configuración de mapeo guardada: " + selected.size() + " tablas seleccionadas.");
        } else {
            WebUtil.flash(req, "error", "La configuración tiene " + v.getErrors().size()
                    + " error(es) que bloquean la ejecución. Revíselos abajo.");
        }
        return v.isValid();
    }
}
