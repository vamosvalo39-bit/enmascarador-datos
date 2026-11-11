package pe.edu.upt.enmascarador.web;

import jakarta.servlet.ServletException;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import java.io.IOException;
import java.sql.SQLException;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import pe.edu.upt.enmascarador.model.User;
import pe.edu.upt.enmascarador.support.TelemetryService;

/**
 * Inicio y cierre de sesión (RF001). Contraseñas verificadas con Argon2, sesión de 30 minutos de inactividad,
 * regeneración del identificador de sesión y bloqueo temporal tras 5 intentos fallidos.
 */
@WebServlet(urlPatterns = {"/login", "/logout", ""})
public class AuthServlet extends HttpServlet {

    private static final Logger LOG = LogManager.getLogger(AuthServlet.class);
    private static final int MAX_ATTEMPTS = 5;
    private static final long LOCK_MILLIS = 5 * 60 * 1000L;

    private record Attempts(int count, long lockedUntil) {
    }

    private final Map<String, Attempts> attempts = new ConcurrentHashMap<>();

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws ServletException, IOException {
        String path = req.getServletPath();
        if ("/logout".equals(path)) {
            WebUtil.redirect(req, resp, "/dashboard");
            return;
        }
        if (WebUtil.currentUser(req) != null) {
            WebUtil.redirect(req, resp, "/dashboard");
            return;
        }
        if ("".equals(path)) {
            WebUtil.redirect(req, resp, "/login");
            return;
        }
        req.setAttribute("showDemoUsers", AppContext.get().getConfig().isSeedDemoUsers());
        req.setAttribute("defaultAdminPassword", AppContext.get().getConfig().isDefaultAdminPassword());
        WebUtil.render(req, resp, "LoginView", "login");
    }

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws ServletException, IOException {
        if ("/logout".equals(req.getServletPath())) {
            logout(req, resp);
            return;
        }
        login(req, resp);
    }

    private void login(HttpServletRequest req, HttpServletResponse resp) throws ServletException, IOException {
        String username = WebUtil.param(req, "username").toLowerCase(Locale.ROOT);
        String password = req.getParameter("password");
        Attempts a = attempts.get(username);
        if (a != null && a.lockedUntil() > System.currentTimeMillis()) {
            WebUtil.flash(req, "error", "Usuario bloqueado temporalmente por intentos fallidos. Espere 5 minutos.");
            WebUtil.redirect(req, resp, "/login");
            return;
        }
        User user;
        try {
            user = AppContext.get().getUserDao().findByUsername(username);
        } catch (SQLException e) {
            throw new ServletException(e);
        }
        if (user == null || !user.isActive() || !user.verifyPassword(password)) {
            int count = (a == null ? 0 : a.count()) + 1;
            attempts.put(username, new Attempts(count, count >= MAX_ATTEMPTS ? System.currentTimeMillis() + LOCK_MILLIS : 0));
            LOG.warn("Inicio de sesión fallido para '{}' desde {}", username, req.getRemoteAddr());
            TelemetryService.get().recordLogin(false);
            WebUtil.flash(req, "error", "Usuario o contraseña incorrectos.");
            WebUtil.redirect(req, resp, "/login");
            return;
        }
        attempts.remove(username);

        // Nueva sesión para evitar fijación de sesión
        HttpSession old = req.getSession(false);
        if (old != null) {
            old.invalidate();
        }
        HttpSession session = req.getSession(true);
        session.setMaxInactiveInterval(30 * 60);
        user.setPasswordHash(null);
        session.setAttribute(WebUtil.USER, user);
        WebUtil.csrfToken(session);
        try {
            AppContext.get().getUserDao().touchLastLogin(user.getId());
        } catch (SQLException e) {
            LOG.warn("No se pudo actualizar el último acceso", e);
        }
        LOG.info("Inicio de sesión: {} ({})", user.getUsername(), user.getRole());
        TelemetryService.get().recordLogin(true);
        WebUtil.redirect(req, resp, "/dashboard");
    }

    private void logout(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        HttpSession s = req.getSession(false);
        if (s != null) {
            LOG.info("Cierre de sesión: {}", WebUtil.username(req));
            s.invalidate();
        }
        req.getSession(true);
        WebUtil.flash(req, "ok", "Sesión cerrada correctamente.");
        WebUtil.redirect(req, resp, "/login");
    }
}
