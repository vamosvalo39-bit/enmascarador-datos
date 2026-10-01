package pe.edu.upt.enmascarador.dao;

import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.Properties;
import org.sqlite.SQLiteConfig;
import pe.edu.upt.enmascarador.model.ConnectionProfile;
import pe.edu.upt.enmascarador.model.DbEngine;

/**
 * Apertura de conexiones JDBC hacia las BD origen y destino (RF003).
 * La BD origen siempre se abre en modo solo lectura (RN01).
 */
public final class ConnectionManager {

    static {
        DriverManager.setLoginTimeout(10);
        for (String driver : new String[] {"org.sqlite.JDBC", "org.postgresql.Driver", "org.mariadb.jdbc.Driver"}) {
            try {
                Class.forName(driver);
            } catch (ClassNotFoundException ignored) {
                // El controlador no está en el classpath
            }
        }
    }

    private ConnectionManager() {
    }

    /** Abre la BD origen en modo solo lectura: ninguna sentencia de escritura puede ejecutarse sobre ella. */
    public static Connection openSource(ConnectionProfile p) throws SQLException {
        Connection conn;
        if (p.getEngine() == DbEngine.SQLITE) {
            SQLiteConfig config = new SQLiteConfig();
            config.setReadOnly(true);
            config.setBusyTimeout(10_000);
            conn = DriverManager.getConnection(p.toJdbcUrl(), config.toProperties());
        } else {
            conn = DriverManager.getConnection(p.toJdbcUrl(), credentials(p));
            conn.setReadOnly(true);
        }
        // Sin autocommit para que PostgreSQL use cursores (lectura por bloques de 1 000 filas)
        conn.setAutoCommit(false);
        return conn;
    }

    /** Abre la BD destino (lectura y escritura). */
    public static Connection openDestination(ConnectionProfile p) throws SQLException {
        Connection conn;
        if (p.getEngine() == DbEngine.SQLITE) {
            SQLiteConfig config = new SQLiteConfig();
            config.setBusyTimeout(10_000);
            config.setJournalMode(SQLiteConfig.JournalMode.WAL);
            config.setSynchronous(SQLiteConfig.SynchronousMode.NORMAL);
            conn = DriverManager.getConnection(p.toJdbcUrl(), config.toProperties());
        } else {
            conn = DriverManager.getConnection(p.toJdbcUrl(), credentials(p));
        }
        conn.setAutoCommit(false);
        return conn;
    }

    /** Prueba de conectividad: devuelve el producto y la versión del servidor. */
    public static String test(ConnectionProfile p) throws SQLException {
        try (Connection conn = openSource(p)) {
            if (!conn.isValid(5)) {
                throw new SQLException("La conexión no respondió a tiempo");
            }
            DatabaseMetaData md = conn.getMetaData();
            return md.getDatabaseProductName() + " " + md.getDatabaseProductVersion();
        }
    }

    private static Properties credentials(ConnectionProfile p) {
        Properties props = new Properties();
        if (p.getUser() != null) {
            props.setProperty("user", p.getUser());
        }
        if (p.getPassword() != null) {
            props.setProperty("password", p.getPassword());
        }
        props.setProperty("connectTimeout", p.getEngine() == DbEngine.POSTGRESQL ? "10" : "10000");
        return props;
    }

    public static void closeQuietly(AutoCloseable c) {
        if (c != null) {
            try {
                c.close();
            } catch (Exception ignored) {
                // nada que hacer
            }
        }
    }
}
