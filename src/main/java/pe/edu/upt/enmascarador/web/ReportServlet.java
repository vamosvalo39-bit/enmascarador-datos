package pe.edu.upt.enmascarador.web;

import jakarta.servlet.ServletException;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.io.PrintWriter;
import java.sql.SQLException;
import java.util.List;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import pe.edu.upt.enmascarador.model.ExecutionDetail;
import pe.edu.upt.enmascarador.model.ExecutionRecord;

/**
 * Historial de auditoría y reportes CSV (RF014 / RF015 / DS-03). Los CSV se generan bajo demanda desde el
 * historial guardado en la BD interna y se descargan de inmediato: no se almacenan en disco.
 */
@WebServlet(urlPatterns = {"/historial", "/historial/detalle", "/reportes/csv", "/reportes/historial.csv"})
public class ReportServlet extends HttpServlet {

    private static final Logger LOG = LogManager.getLogger(ReportServlet.class);

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws ServletException, IOException {
        try {
            switch (req.getServletPath()) {
                case "/historial" -> list(req, resp);
                case "/historial/detalle" -> detail(req, resp);
                case "/reportes/csv" -> executionCsv(req, resp);
                case "/reportes/historial.csv" -> historyCsv(req, resp);
                default -> resp.sendError(HttpServletResponse.SC_NOT_FOUND);
            }
        } catch (SQLException e) {
            throw new ServletException(e);
        }
    }

    private void list(HttpServletRequest req, HttpServletResponse resp) throws SQLException, ServletException, IOException {
        String user = WebUtil.param(req, "usuario");
        String mode = WebUtil.param(req, "modo");
        String status = WebUtil.param(req, "estado");
        req.setAttribute("executions", AppContext.get().getAuditDao().search(user, mode, status, 200));
        req.setAttribute("fUser", user);
        req.setAttribute("fMode", mode);
        req.setAttribute("fStatus", status);
        WebUtil.render(req, resp, "AuditReportView", "historial");
    }

    private void detail(HttpServletRequest req, HttpServletResponse resp) throws SQLException, ServletException, IOException {
        ExecutionRecord r = AppContext.get().getAuditDao().findById(WebUtil.intParam(req, "id", -1));
        if (r == null) {
            WebUtil.flash(req, "error", "La ejecución solicitada no existe.");
            WebUtil.redirect(req, resp, "/historial");
            return;
        }
        req.setAttribute("execution", r);
        WebUtil.render(req, resp, "AuditDetailView", "historial");
    }

    private static PrintWriter csvWriter(HttpServletResponse resp, String fileName) throws IOException {
        resp.setContentType("text/csv;charset=UTF-8");
        resp.setHeader("Content-Disposition", "attachment; filename=\"" + fileName + "\"");
        PrintWriter w = resp.getWriter();
        w.write('﻿'); // BOM para que Excel reconozca UTF-8
        return w;
    }

    /** Escapa un valor CSV y neutraliza fórmulas (inyección CSV en Excel). */
    static String csv(Object value) {
        if (value == null) {
            return "";
        }
        String s = value.toString();
        if (!s.isEmpty() && "=+-@\t\r".indexOf(s.charAt(0)) >= 0) {
            s = "'" + s;
        }
        if (s.contains(",") || s.contains("\"") || s.contains("\n") || s.contains(";")) {
            s = "\"" + s.replace("\"", "\"\"") + "\"";
        }
        return s;
    }

    private static void row(PrintWriter w, Object... values) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < values.length; i++) {
            sb.append(i > 0 ? "," : "").append(csv(values[i]));
        }
        w.write(sb.append("\r\n").toString());
    }

    private void executionCsv(HttpServletRequest req, HttpServletResponse resp) throws SQLException, IOException {
        ExecutionRecord r = AppContext.get().getAuditDao().findById(WebUtil.intParam(req, "id", -1));
        if (r == null) {
            resp.sendError(HttpServletResponse.SC_NOT_FOUND);
            return;
        }
        LOG.info("{} descargó el reporte CSV de la ejecución {}", WebUtil.username(req), r.getId());
        PrintWriter w = csvWriter(resp, "reporte_ejecucion_" + r.getId() + ".csv");
        row(w, "Reporte de enmascaramiento - Enmascarador de Datos en BD");
        row(w, "Ejecución", r.getId());
        row(w, "Modo", r.getModeLabel());
        row(w, "Estado", r.getStatus());
        row(w, "Usuario", r.getUsername());
        row(w, "Inicio", r.getStartedAt());
        row(w, "Fin", r.getFinishedAt());
        row(w, "Duración (ms)", r.getDurationMillis());
        row(w, "Origen", r.getSource());
        row(w, "Destino", r.getDestination());
        row(w, "Perfil", r.getProfile() == null ? "Detección automática" : r.getProfile());
        row(w, "Tablas", r.getTables());
        row(w, "Registros procesados", r.getRows());
        row(w, "Columnas enmascaradas", r.getMaskedColumns());
        row(w, "Registros por minuto", r.getRowsPerMinute());
        row(w, "Registros huérfanos (FK)", r.getOrphans());
        row(w, "Mensaje", r.getMessage());
        row(w, "Nota", "El reporte no contiene datos originales ni enmascarados, ni la semilla secreta.");
        w.write("\r\n");
        row(w, "tabla", "registros", "columnas_enmascaradas (columna:tecnica)", "estado", "duracion_ms");
        for (ExecutionDetail d : r.getDetails()) {
            row(w, d.getTable(), d.getRows(), d.getColumns(), d.getStatus(), d.getMillis());
        }
        w.flush();
    }

    private void historyCsv(HttpServletRequest req, HttpServletResponse resp) throws SQLException, IOException {
        List<ExecutionRecord> list = AppContext.get().getAuditDao().search(WebUtil.param(req, "usuario"),
                WebUtil.param(req, "modo"), WebUtil.param(req, "estado"), 1000);
        LOG.info("{} descargó el historial CSV ({} registros)", WebUtil.username(req), list.size());
        PrintWriter w = csvWriter(resp, "historial_ejecuciones.csv");
        row(w, "id", "usuario", "modo", "estado", "inicio", "fin", "duracion_ms", "motor_origen", "origen", "motor_destino",
                "destino", "perfil", "tablas", "registros", "columnas_enmascaradas", "registros_por_minuto", "huerfanos", "mensaje");
        for (ExecutionRecord r : list) {
            row(w, r.getId(), r.getUsername(), r.getMode(), r.getStatus(), r.getStartedAt(), r.getFinishedAt(),
                    r.getDurationMillis(), r.getSourceEngine(), r.getSource(), r.getDestinationEngine(), r.getDestination(),
                    r.getProfile(), r.getTables(), r.getRows(), r.getMaskedColumns(), r.getRowsPerMinute(), r.getOrphans(),
                    r.getMessage());
        }
        w.flush();
    }
}
