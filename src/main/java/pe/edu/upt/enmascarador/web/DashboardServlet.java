package pe.edu.upt.enmascarador.web;

import jakarta.servlet.ServletException;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import java.io.IOException;
import java.sql.SQLException;
import pe.edu.upt.enmascarador.model.RoleEnum;
import pe.edu.upt.enmascarador.model.User;

/** Panel principal: resumen, flujo de trabajo y estado de la configuración. */
@WebServlet(urlPatterns = {"/dashboard", "/health"})
public class DashboardServlet extends HttpServlet {

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws ServletException, IOException {
        if ("/health".equals(req.getServletPath())) {
            resp.setContentType("text/plain;charset=UTF-8");
            resp.getWriter().write("OK");
            return;
        }
        User user = WebUtil.currentUser(req);
        HttpSession s = req.getSession();
        try {
            long[] totals = AppContext.get().getAuditDao().totals();
            req.setAttribute("totalExecutions", totals[0]);
            req.setAttribute("totalRows", totals[1]);
            req.setAttribute("totalDefinitive", totals[2]);
            if (user.hasRole(RoleEnum.ADMIN, RoleEnum.AUDITOR)) {
                req.setAttribute("recent", AppContext.get().getAuditDao().search(null, null, null, 5));
            }
        } catch (SQLException e) {
            throw new ServletException(e);
        }
        req.setAttribute("hasSchema", s.getAttribute(WebUtil.SCHEMA) != null);
        req.setAttribute("hasRules", s.getAttribute(WebUtil.RULES) != null);
        req.setAttribute("roles", RoleEnum.values());
        WebUtil.render(req, resp, "DashboardView", "dashboard");
    }
}
