package pe.edu.upt.enmascarador.web;

import jakarta.servlet.ServletContextEvent;
import jakarta.servlet.ServletContextListener;
import jakarta.servlet.annotation.WebListener;
import jakarta.servlet.http.HttpSessionEvent;
import jakarta.servlet.http.HttpSessionListener;
import java.sql.Driver;
import java.sql.DriverManager;
import java.util.Enumeration;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import pe.edu.upt.enmascarador.model.ConnectionProfile;
import pe.edu.upt.enmascarador.service.JobManager;

/** Inicializa los servicios al desplegar y elimina archivos temporales al cerrar cada sesión. */
@WebListener
public class AppContextListener implements ServletContextListener, HttpSessionListener {

    private static final Logger LOG = LogManager.getLogger(AppContextListener.class);

    @Override
    public void contextInitialized(ServletContextEvent sce) {
        try {
            AppContext.init();
        } catch (Exception e) {
            LOG.fatal("No se pudo iniciar la aplicación", e);
            throw new IllegalStateException("No se pudo iniciar la aplicación: " + e.getMessage(), e);
        }
    }

    @Override
    public void contextDestroyed(ServletContextEvent sce) {
        AppContext.shutdown();
        ClassLoader cl = Thread.currentThread().getContextClassLoader();
        Enumeration<Driver> drivers = DriverManager.getDrivers();
        while (drivers.hasMoreElements()) {
            Driver d = drivers.nextElement();
            if (d.getClass().getClassLoader() == cl) {
                try {
                    DriverManager.deregisterDriver(d);
                } catch (Exception ignored) {
                    // se intenta con el siguiente
                }
            }
        }
    }

    /** RN06: al expirar o cerrar la sesión se borra el archivo SQLite subido por el usuario. */
    @Override
    public void sessionDestroyed(HttpSessionEvent se) {
        Object source = se.getSession().getAttribute(WebUtil.SOURCE);
        if (source instanceof ConnectionProfile p && p.getKind() == ConnectionProfile.Kind.UPLOAD) {
            JobManager.deleteQuietly(p.getSqliteFile());
        }
    }
}
