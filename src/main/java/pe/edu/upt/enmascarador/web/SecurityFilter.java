package pe.edu.upt.enmascarador.web;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.annotation.WebFilter;
import jakarta.servlet.http.HttpFilter;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.sql.SQLException;
import java.util.LinkedHashMap;
import java.util.Map;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import pe.edu.upt.enmascarador.model.RoleEnum;
import pe.edu.upt.enmascarador.model.User;
import pe.edu.upt.enmascarador.support.TelemetryService;

/**
 * Filtro de seguridad: autenticación obligatoria, control de acceso por rol (RF002 / RN08), protección CSRF en
 * formularios POST, cabeceras de seguridad HTTP y medición de cada petición para la telemetría.
 *
 * <p>La API REST ({@code /api/v1/*}) y las métricas ({@code /metrics}) aceptan además un token personal en la cabecera
 * {@code Authorization: Bearer enm_…}; esas peticiones no usan cookies, así que no necesitan token CSRF.
 */
@WebFilter("/*")
public class SecurityFilter extends HttpFilter {

    private static final Logger LOG = LogManager.getLogger(SecurityFilter.class);

    /** Prefijo de ruta → roles permitidos. Las rutas no listadas solo requieren sesión iniciada. */
    private static final Map<String, RoleEnum[]> ACCESS = new LinkedHashMap<>();

    static {
        RoleEnum[] adminDev = {RoleEnum.ADMIN, RoleEnum.DEVELOPER};
        RoleEnum[] adminAuditor = {RoleEnum.ADMIN, RoleEnum.AUDITOR};
        ACCESS.put("/conexion", adminDev);
        ACCESS.put("/esquema", adminDev);
        ACCESS.put("/dryrun", adminDev);
        ACCESS.put("/ejecutar", new RoleEnum[] {RoleEnum.ADMIN});
        ACCESS.put("/trabajo", new RoleEnum[] {RoleEnum.ADMIN});
        ACCESS.put("/usuarios", new RoleEnum[] {RoleEnum.ADMIN});
        ACCESS.put("/historial", adminAuditor);
        ACCESS.put("/reportes", adminAuditor);
        ACCESS.put("/uso", adminAuditor);
        ACCESS.put("/metrics", adminAuditor);
    }

    @Override
    protected void doFilter(HttpServletRequest req, HttpServletResponse resp, FilterChain chain)
            throws IOException, ServletException {
        long start = System.nanoTime();
        String path = req.getRequestURI().substring(req.getContextPath().length());
        try {
            handle(req, resp, chain, path);
        } finally {
            if (!path.startsWith("/assets/")) {
                TelemetryService.get().recordHttp(path.startsWith("/api/"), resp.getStatus(), System.nanoTime() - start);
            }
        }
    }

    private void handle(HttpServletRequest req, HttpServletResponse resp, FilterChain chain, String path)
            throws IOException, ServletException {
        req.setCharacterEncoding("UTF-8");
        addSecurityHeaders(resp);

        if (path.startsWith("/assets/") || path.equals("/favicon.ico") || path.equals("/health")) {
            chain.doFilter(req, resp);
            return;
        }
        resp.setHeader("Cache-Control", "no-store");

        if (path.startsWith("/api/") || path.equals("/metrics")) {
            User apiUser = bearerUser(req);
            if (apiUser != null) {
                if (path.equals("/metrics") && !apiUser.hasRole(RoleEnum.ADMIN, RoleEnum.AUDITOR)) {
                    ApiServlet.error(resp, HttpServletResponse.SC_FORBIDDEN, "Su rol no tiene acceso a las métricas.");
                    return;
                }
                req.setAttribute(ApiServlet.API_USER, apiUser);
                chain.doFilter(req, resp);
                return;
            }
            if (path.startsWith("/api/") && !"/api/v1/salud".equals(path)) {
                ApiServlet.error(resp, HttpServletResponse.SC_UNAUTHORIZED,
                        "Falta un token válido. Cree uno en «Mi cuenta» y envíelo como «Authorization: Bearer enm_…».");
                return;
            }
            if (path.startsWith("/api/")) {
                chain.doFilter(req, resp);
                return;
            }
            // /metrics sin token: sigue el flujo normal y requiere una sesión de Administrador o Auditor
        }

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

    /** Usuario activo dueño del token de la cabecera Authorization, o null si no hay token o no es válido. */
    private static User bearerUser(HttpServletRequest req) {
        String header = req.getHeader("Authorization");
        if (header == null || !header.regionMatches(true, 0, "Bearer ", 0, 7)) {
            return null;
        }
        try {
            String username = AppContext.get().getApiTokenDao().authenticate(header.substring(7).trim());
            if (username == null) {
                LOG.warn("Token de API inválido desde {}", req.getRemoteAddr());
                return null;
            }
            User user = AppContext.get().getUserDao().findByUsername(username);
            return user != null && user.isActive() ? user : null;
        } catch (SQLException e) {
            LOG.error("No se pudo validar el token de API", e);
            return null;
        }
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
