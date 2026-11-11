package pe.edu.upt.enmascarador.web;

import jakarta.servlet.ServletException;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.sql.SQLException;
import java.util.Locale;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import pe.edu.upt.enmascarador.dao.UserAccountDAO;
import pe.edu.upt.enmascarador.model.MaskingProfile;
import pe.edu.upt.enmascarador.model.RoleEnum;
import pe.edu.upt.enmascarador.model.Technique;
import pe.edu.upt.enmascarador.model.User;

/** Gestión de usuarios (solo administrador), cambio de contraseña propia y consulta de perfiles. */
@WebServlet(urlPatterns = {"/usuarios", "/cuenta", "/perfiles"})
public class UserServlet extends HttpServlet {

    private static final String NEW_TOKEN = "tokenNuevo";

    private static final Logger LOG = LogManager.getLogger(UserServlet.class);

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws ServletException, IOException {
        try {
            switch (req.getServletPath()) {
                case "/usuarios" -> {
                    req.setAttribute("users", AppContext.get().getUserDao().findAll());
                    req.setAttribute("roles", RoleEnum.values());
                    WebUtil.render(req, resp, "UsersView", "usuarios");
                }
                case "/perfiles" -> {
                    java.util.List<MaskingProfile> profiles = AppContext.get().getProfileDao().findAll();
                    req.setAttribute("profiles", profiles);
                    req.setAttribute("techniques", Technique.values());
                    WebUtil.render(req, resp, "ProfilesView", "perfiles");
                }
                default -> {
                    User me = WebUtil.currentUser(req);
                    req.setAttribute("tokens", AppContext.get().getApiTokenDao().list(me.getUsername()));
                    // El token recién creado se muestra una sola vez y se borra de la sesión
                    req.setAttribute("newToken", req.getSession().getAttribute(NEW_TOKEN));
                    req.getSession().removeAttribute(NEW_TOKEN);
                    req.setAttribute("apiBase", req.getRequestURL().toString().replaceFirst("/cuenta$", ""));
                    WebUtil.render(req, resp, "AccountView", "cuenta");
                }
            }
        } catch (SQLException e) {
            throw new ServletException(e);
        }
    }

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws ServletException, IOException {
        try {
            if ("/cuenta".equals(req.getServletPath())) {
                switch (WebUtil.param(req, "action")) {
                    case "token-create" -> createToken(req, resp);
                    case "token-revoke" -> revokeToken(req, resp);
                    default -> changeOwnPassword(req, resp);
                }
                return;
            }
            if (!"/usuarios".equals(req.getServletPath())) {
                resp.sendError(HttpServletResponse.SC_METHOD_NOT_ALLOWED);
                return;
            }
            switch (WebUtil.param(req, "action")) {
                case "create" -> create(req);
                case "update" -> update(req);
                case "reset" -> reset(req);
                default -> {
                    // acción desconocida
                }
            }
            WebUtil.redirect(req, resp, "/usuarios");
        } catch (SQLException e) {
            throw new ServletException(e);
        }
    }

    /** Política mínima: 8+ caracteres con letras y números. */
    static String passwordProblem(String pwd) {
        if (pwd == null || pwd.length() < 8) {
            return "La contraseña debe tener al menos 8 caracteres.";
        }
        if (!pwd.matches(".*[A-Za-z].*") || !pwd.matches(".*\\d.*")) {
            return "La contraseña debe combinar letras y números.";
        }
        if (pwd.length() > 128) {
            return "La contraseña es demasiado larga.";
        }
        return null;
    }

    private void create(HttpServletRequest req) throws SQLException {
        String username = WebUtil.param(req, "username").toLowerCase(Locale.ROOT);
        String fullName = WebUtil.param(req, "fullName");
        String pwd = req.getParameter("password");
        RoleEnum role;
        try {
            role = RoleEnum.valueOf(WebUtil.param(req, "role"));
        } catch (IllegalArgumentException e) {
            WebUtil.flash(req, "error", "Rol inválido.");
            return;
        }
        if (!username.matches("^[a-z0-9._-]{3,50}$")) {
            WebUtil.flash(req, "error", "El usuario debe tener entre 3 y 50 caracteres (letras, números, punto, guion).");
            return;
        }
        if (fullName.isEmpty() || fullName.length() > 120) {
            WebUtil.flash(req, "error", "Ingrese el nombre completo (máximo 120 caracteres).");
            return;
        }
        String problem = passwordProblem(pwd);
        if (problem != null) {
            WebUtil.flash(req, "error", problem);
            return;
        }
        UserAccountDAO dao = AppContext.get().getUserDao();
        if (dao.findByUsername(username) != null) {
            WebUtil.flash(req, "error", "El usuario «" + username + "» ya existe.");
            return;
        }
        dao.create(username, fullName, pwd, role);
        LOG.info("{} creó el usuario {} con rol {}", WebUtil.username(req), username, role);
        WebUtil.flash(req, "ok", "Usuario «" + username + "» creado con rol " + role.getLabel() + ".");
    }

    private void update(HttpServletRequest req) throws SQLException {
        UserAccountDAO dao = AppContext.get().getUserDao();
        User target = dao.findById(WebUtil.intParam(req, "id", -1));
        if (target == null) {
            WebUtil.flash(req, "error", "Usuario no encontrado.");
            return;
        }
        RoleEnum role;
        try {
            role = RoleEnum.valueOf(WebUtil.param(req, "role"));
        } catch (IllegalArgumentException e) {
            WebUtil.flash(req, "error", "Rol inválido.");
            return;
        }
        boolean active = req.getParameter("active") != null;
        boolean removesAdmin = target.isAdmin() && target.isActive() && (role != RoleEnum.ADMIN || !active);
        if (removesAdmin && dao.countActiveAdmins() <= 1) {
            WebUtil.flash(req, "error", "Debe existir al menos un administrador activo.");
            return;
        }
        dao.updateRoleAndStatus(target.getId(), role, active);
        LOG.info("{} actualizó al usuario {}: rol={}, activo={}", WebUtil.username(req), target.getUsername(), role, active);
        WebUtil.flash(req, "ok", "Usuario «" + target.getUsername() + "» actualizado.");
    }

    private void reset(HttpServletRequest req) throws SQLException {
        UserAccountDAO dao = AppContext.get().getUserDao();
        User target = dao.findById(WebUtil.intParam(req, "id", -1));
        String pwd = req.getParameter("password");
        String problem = passwordProblem(pwd);
        if (target == null || problem != null) {
            WebUtil.flash(req, "error", target == null ? "Usuario no encontrado." : problem);
            return;
        }
        dao.updatePassword(target.getId(), pwd);
        LOG.info("{} restableció la contraseña de {}", WebUtil.username(req), target.getUsername());
        WebUtil.flash(req, "ok", "Contraseña de «" + target.getUsername() + "» restablecida.");
    }

    private void createToken(HttpServletRequest req, HttpServletResponse resp) throws SQLException, IOException {
        User me = WebUtil.currentUser(req);
        String name = WebUtil.param(req, "tokenName");
        if (name.isEmpty() || name.length() > 80) {
            WebUtil.flash(req, "error", "Escriba un nombre para el token (máximo 80 caracteres), por ejemplo «VS Code laptop».");
        } else {
            try {
                String token = AppContext.get().getApiTokenDao().create(me.getUsername(), name);
                req.getSession().setAttribute(NEW_TOKEN, token);
                LOG.info("{} creó el token de API «{}»", me.getUsername(), name);
                WebUtil.flash(req, "ok", "Token «" + name + "» creado. Cópielo ahora: no se volverá a mostrar.");
            } catch (IllegalStateException e) {
                WebUtil.flash(req, "error", e.getMessage());
            }
        }
        WebUtil.redirect(req, resp, "/cuenta");
    }

    private void revokeToken(HttpServletRequest req, HttpServletResponse resp) throws SQLException, IOException {
        User me = WebUtil.currentUser(req);
        if (AppContext.get().getApiTokenDao().revoke(me.getUsername(), WebUtil.intParam(req, "id", -1))) {
            LOG.info("{} revocó un token de API", me.getUsername());
            WebUtil.flash(req, "ok", "Token revocado. Las integraciones que lo usaban dejarán de funcionar.");
        } else {
            WebUtil.flash(req, "error", "Token no encontrado.");
        }
        WebUtil.redirect(req, resp, "/cuenta");
    }

    private void changeOwnPassword(HttpServletRequest req, HttpServletResponse resp) throws SQLException, IOException {
        User me = WebUtil.currentUser(req);
        User stored = AppContext.get().getUserDao().findById(me.getId());
        String current = req.getParameter("current");
        String pwd = req.getParameter("password");
        String confirm = req.getParameter("confirm");
        if (stored == null || !stored.verifyPassword(current)) {
            WebUtil.flash(req, "error", "La contraseña actual no es correcta.");
        } else if (pwd == null || !pwd.equals(confirm)) {
            WebUtil.flash(req, "error", "La nueva contraseña y su confirmación no coinciden.");
        } else if (passwordProblem(pwd) != null) {
            WebUtil.flash(req, "error", passwordProblem(pwd));
        } else {
            AppContext.get().getUserDao().updatePassword(me.getId(), pwd);
            LOG.info("{} cambió su contraseña", me.getUsername());
            WebUtil.flash(req, "ok", "Contraseña actualizada correctamente.");
        }
        WebUtil.redirect(req, resp, "/cuenta");
    }
}
