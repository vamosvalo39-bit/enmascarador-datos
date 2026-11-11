package pe.edu.upt.enmascarador.web;

import com.google.gson.Gson;
import jakarta.servlet.ServletException;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.sql.SQLException;
import pe.edu.upt.enmascarador.model.UsageStats;
import pe.edu.upt.enmascarador.service.UsageService;
import pe.edu.upt.enmascarador.support.TelemetryService;

/**
 * Dashboard de utilización del producto ({@code /uso}) y métricas en formato Prometheus ({@code /metrics}).
 * Acceso: Administrador y Auditor (o un token personal de esos roles para {@code /metrics}).
 */
@WebServlet(urlPatterns = {"/uso", "/metrics"})
public class UsageServlet extends HttpServlet {

    private static final Gson GSON = new Gson();

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws ServletException, IOException {
        if ("/metrics".equals(req.getServletPath())) {
            resp.setContentType("text/plain; version=0.0.4; charset=UTF-8");
            resp.getWriter().write(TelemetryService.get().prometheus());
            return;
        }
        int days = WebUtil.intParam(req, "dias", UsageService.DEFAULT_DAYS);
        try {
            UsageStats stats = AppContext.get().getUsageService().stats(days);
            req.setAttribute("stats", stats);
            req.setAttribute("periods", UsageService.PERIODS);
            req.setAttribute("telemetry", TelemetryService.get().snapshot());
            // Datos de los gráficos como JSON en atributos data-*: la CSP no permite scripts en línea
            req.setAttribute("byDayJson", GSON.toJson(stats.getByDay()));
            req.setAttribute("byTechniqueJson", GSON.toJson(stats.getByTechnique()));
            req.setAttribute("byEngineJson", GSON.toJson(stats.getByEngine()));
        } catch (SQLException e) {
            throw new ServletException(e);
        }
        WebUtil.render(req, resp, "UsageDashboardView", "uso");
    }
}
