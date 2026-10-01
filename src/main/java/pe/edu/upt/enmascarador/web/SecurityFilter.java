package pe.edu.upt.enmascarador.web;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.annotation.WebFilter;
import jakarta.servlet.http.HttpFilter;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.Map;
import pe.edu.upt.enmascarador.model.RoleEnum;
import pe.edu.upt.enmascarador.model.User;

/**
 * Filtro de seguridad: autenticación obligatoria, control de acceso por rol (RF002 / RN08), protección CSRF en
 * formularios POST y cabeceras de seguridad HTTP.
 */
@WebFilter("/*")
public class SecurityFilter extends HttpFilter {

    /** Prefijo de ruta → roles permitidos. Las rutas no listadas solo requieren sesión iniciada. */
    private static final Map<String, RoleEnum[]> ACCESS = new LinkedHashMap<>();

    static {
        RoleEnum[] adminDev = {RoleEnum.ADMIN, RoleEnum.DEVELOPER};
        ACCESS.put("/conexion", adminDev);
        ACCESS.put("/esquema", adminDev);
        ACCESS.put("/dryrun", adminDev);
        ACCESS.put("/ejecutar", new RoleEnum[] {RoleEnum.ADMIN});
        ACCESS.put("/trabajo", new RoleEnum[] {RoleEnum.ADMIN});
        ACCESS.put("/usuarios", new RoleEnum[] {RoleEnum.ADMIN});
        ACCESS.put("/historial", new RoleEnum[] {RoleEnum.ADMIN, RoleEnum.AUDITOR});
        ACCESS.put("/reportes", new RoleEnum[] {RoleEnum.ADMIN, RoleEnum.AUDITOR});
    }

    @Override
    protected void doFilter(HttpServletRequest req, HttpServletResponse resp, FilterChain chain)
            throws IOException, ServletException {
        req.setCharacterEncoding("UTF-8");
        addSecurityHeaders(resp);
        String path = req.getRequestURI().substring(req.getContextPath().length());

        if (path.startsWith("/assets/") || path.equals("/favicon.ico") || path.equals("/health")) {
            chain.doFilter(req, resp);
            return;
        }
        resp.setHeader("Cache-Control", "no-store");

        if (path.equals("/login")) {
            if ("POST".equalsIgnoreCase(req.getMethod()) && !WebUtil.validCsrf(req)) {
                WebUtil.flash(req, "error", "La sesión del formulario expiró. Intente nuevamente.");
                WebUtil.redirect(req, resp, "/login");
                return;
            }
            chain.doFilter(req, resp);
            return;
        }

        User user = WebUtil.currentUser(req);
        if (user == null) {
            if (isAjax(req)) {
                resp.sendError(HttpServletResponse.SC_UNAUTHORIZED);
            } else {
                WebUtil.redirect(req, resp, "/login");
            }
            return;
        }

        for (Map.Entry<String, RoleEnum[]> e : ACCESS.entrySet()) {
            if (path.equals(e.getKey()) || path.startsWith(e.getKey() + "/")) {
                if (!user.hasRole(e.getValue())) {
                    resp.setStatus(HttpServletResponse.SC_FORBIDDEN);
                    req.setAttribute("errorTitle", "Acceso denegado");
                    req.setAttribute("errorMessage", "Su rol (" + user.getRole().getLabel()
                            + ") no tiene permiso para esta sección.");
                    WebUtil.render(req, resp, "ErrorView", "");
                    return;
                }
                break;
            }
        }

        if ("POST".equalsIgnoreCase(req.getMethod()) && !WebUtil.validCsrf(req)) {
            resp.setStatus(HttpServletResponse.SC_FORBIDDEN);
            req.setAttribute("errorTitle", "Solicitud rechazada");
            req.setAttribute("errorMessage", "El token de seguridad del formulario no es válido. Recargue la página e intente de nuevo.");
            WebUtil.render(req, resp, "ErrorView", "");
            return;
        }
        chain.doFilter(req, resp);
    }

    private static boolean isAjax(HttpServletRequest req) {
        String accept = req.getHeader("Accept");
        return accept != null && accept.contains("application/json");
    }

    private static void addSecurityHeaders(HttpServletResponse resp) {
        resp.setHeader("X-Content-Type-Options", "nosniff");
        resp.setHeader("X-Frame-Options", "DENY");
        resp.setHeader("Referrer-Policy", "same-origin");
        resp.setHeader("Content-Security-Policy",
                "default-src 'self'; img-src 'self' data:; style-src 'self'; script-src 'self'; form-action 'self'; frame-ancestors 'none'");
    }
}
