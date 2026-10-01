package pe.edu.upt.enmascarador.web;

import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import java.io.IOException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import pe.edu.upt.enmascarador.model.User;

/** Utilidades comunes de los servlets: sesión, mensajes flash, CSRF y renderizado de vistas. */
public final class WebUtil {

    public static final String USER = "usuario";
    public static final String SOURCE = "origen";
    public static final String SCHEMA = "esquema";
    public static final String RULES = "reglas";
    public static final String TABLES = "tablasSeleccionadas";
    public static final String PROFILE = "perfilAplicado";
    public static final String LAST_JOB = "ultimoJob";
    public static final String CSRF = "csrfToken";
    private static final String FLASH = "flash";

    private static final SecureRandom RANDOM = new SecureRandom();

    private WebUtil() {
    }

    /** Mensaje para mostrar tras una redirección (tipo: ok, error, warn, info). */
    public record Flash(String type, String text) {
        public String getType() {
            return type;
        }

        public String getText() {
            return text;
        }
    }

    public static User currentUser(HttpServletRequest req) {
        HttpSession s = req.getSession(false);
        return s == null ? null : (User) s.getAttribute(USER);
    }

    public static String username(HttpServletRequest req) {
        User u = currentUser(req);
        return u == null ? "anónimo" : u.getUsername();
    }

    @SuppressWarnings("unchecked")
    public static void flash(HttpServletRequest req, String type, String text) {
        HttpSession s = req.getSession();
        List<Flash> list = (List<Flash>) s.getAttribute(FLASH);
        if (list == null) {
            list = new ArrayList<>();
            s.setAttribute(FLASH, list);
        }
        list.add(new Flash(type, text));
    }

    @SuppressWarnings("unchecked")
    private static List<Flash> takeFlash(HttpServletRequest req) {
        HttpSession s = req.getSession(false);
        if (s == null) {
            return List.of();
        }
        List<Flash> list = (List<Flash>) s.getAttribute(FLASH);
        s.removeAttribute(FLASH);
        return list == null ? List.of() : list;
    }

    public static String csrfToken(HttpSession session) {
        String token = (String) session.getAttribute(CSRF);
        if (token == null) {
            byte[] b = new byte[32];
            RANDOM.nextBytes(b);
            token = Base64.getUrlEncoder().withoutPadding().encodeToString(b);
            session.setAttribute(CSRF, token);
        }
        return token;
    }

    public static boolean validCsrf(HttpServletRequest req) {
        HttpSession s = req.getSession(false);
        if (s == null || s.getAttribute(CSRF) == null) {
            return false;
        }
        String sent = req.getParameter("_csrf");
        if (sent == null) {
            sent = req.getHeader("X-CSRF-Token");
        }
        if (sent == null) {
            return false;
        }
        return MessageDigest.isEqual(sent.getBytes(StandardCharsets.UTF_8),
                ((String) s.getAttribute(CSRF)).getBytes(StandardCharsets.UTF_8));
    }

    /** Muestra una vista JSP de /WEB-INF/views con el menú activo indicado. */
    public static void render(HttpServletRequest req, HttpServletResponse resp, String view, String activeMenu)
            throws ServletException, IOException {
        req.setAttribute("activeMenu", activeMenu);
        req.setAttribute("flashes", takeFlash(req));
        req.setAttribute("currentUser", currentUser(req));
        req.setAttribute("saltFromEnv", AppContext.get().getConfig().isSaltFromEnvironment());
        HttpSession s = req.getSession();
        req.setAttribute("csrf", csrfToken(s));
        req.setAttribute("source", s.getAttribute(SOURCE));
        req.getRequestDispatcher("/WEB-INF/views/" + view + ".jsp").forward(req, resp);
    }

    public static void redirect(HttpServletRequest req, HttpServletResponse resp, String path) throws IOException {
        resp.sendRedirect(req.getContextPath() + path);
    }

    public static String param(HttpServletRequest req, String name) {
        String v = req.getParameter(name);
        return v == null ? "" : v.trim();
    }

    public static int intParam(HttpServletRequest req, String name, int def) {
        try {
            return Integer.parseInt(param(req, name));
        } catch (NumberFormatException e) {
            return def;
        }
    }

    /** Limpia el estado de trabajo (esquema y reglas) cuando cambia la conexión origen. */
    public static void resetWorkspace(HttpSession s) {
        s.removeAttribute(SCHEMA);
        s.removeAttribute(RULES);
        s.removeAttribute(TABLES);
        s.removeAttribute(PROFILE);
    }
}
