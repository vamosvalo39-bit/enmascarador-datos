package pe.edu.upt.enmascarador.dao;

import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import pe.edu.upt.enmascarador.model.DbEngine;

/**
 * BD interna de la aplicación (usuarios, perfiles e historial de ejecuciones). Por defecto es un archivo SQLite
 * local; en la nube se recomienda PostgreSQL (APP_DB_URL o DATABASE_URL). Nunca guarda datos enmascarados,
 * credenciales de BD de terceros ni la semilla.
 */
public final class AppDatabase {

    private static final Logger LOG = LogManager.getLogger(AppDatabase.class);
    private static final DateTimeFormatter TS = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private final HikariDataSource dataSource;
    private final DbEngine engine;

    public AppDatabase(String url, String user, String password) {
        this.engine = DbEngine.fromJdbcUrl(url);
        HikariConfig cfg = new HikariConfig();
        cfg.setJdbcUrl(url);
        // En Tomcat los drivers de WEB-INF/lib no se registran solos en DriverManager: se indica la clase
        cfg.setDriverClassName(switch (engine) {
            case SQLITE -> "org.sqlite.JDBC";
            case POSTGRESQL -> "org.postgresql.Driver";
            case MYSQL -> "org.mariadb.jdbc.Driver";
        });
        if (user != null) {
            cfg.setUsername(user);
        }
        if (password != null) {
            cfg.setPassword(password);
        }
        cfg.setPoolName("enmascarador-app");
        cfg.setMaximumPoolSize(engine == DbEngine.SQLITE ? 1 : 5);
        cfg.setConnectionTimeout(15_000);
        if (engine == DbEngine.SQLITE) {
            cfg.addDataSourceProperty("busy_timeout", "10000");
            cfg.setConnectionInitSql("PRAGMA foreign_keys = ON");
        }
        this.dataSource = new HikariDataSource(cfg);
    }

    public Connection getConnection() throws SQLException {
        return dataSource.getConnection();
    }

    public DbEngine getEngine() {
        return engine;
    }

    public static String now() {
        return LocalDateTime.now().format(TS);
    }

    /** Crea las tablas si no existen (DDL compatible con SQLite, PostgreSQL y MySQL). */
    public void initSchema() throws SQLException {
        String id = switch (engine) {
            case SQLITE -> "INTEGER PRIMARY KEY AUTOINCREMENT";
            case POSTGRESQL -> "SERIAL PRIMARY KEY";
            case MYSQL -> "INT AUTO_INCREMENT PRIMARY KEY";
        };
        String text = engine == DbEngine.MYSQL ? "LONGTEXT" : "TEXT";
        List<String> ddl = List.of(
                "CREATE TABLE IF NOT EXISTS usuario ("
                        + " id " + id + ","
                        + " username VARCHAR(50) NOT NULL UNIQUE,"
                        + " nombre_completo VARCHAR(120) NOT NULL,"
                        + " password_hash VARCHAR(255) NOT NULL,"
                        + " rol VARCHAR(20) NOT NULL,"
                        + " activo INTEGER NOT NULL DEFAULT 1,"
                        + " creado_en VARCHAR(19) NOT NULL,"
                        + " ultimo_acceso VARCHAR(19))",
                "CREATE TABLE IF NOT EXISTS perfil ("
                        + " id " + id + ","
                        + " codigo VARCHAR(30) NOT NULL UNIQUE,"
                        + " nombre VARCHAR(80) NOT NULL,"
                        + " descripcion VARCHAR(400))",
                "CREATE TABLE IF NOT EXISTS perfil_regla ("
                        + " id " + id + ","
                        + " perfil_id INTEGER NOT NULL REFERENCES perfil(id),"
                        + " patron VARCHAR(300) NOT NULL,"
                        + " tecnica VARCHAR(30) NOT NULL,"
                        + " prioridad INTEGER NOT NULL)",
                "CREATE TABLE IF NOT EXISTS ejecucion ("
                        + " id " + id + ","
                        + " usuario VARCHAR(50) NOT NULL,"
                        + " modo VARCHAR(20) NOT NULL,"
                        + " estado VARCHAR(20) NOT NULL,"
                        + " motor_origen VARCHAR(20),"
                        + " origen VARCHAR(300),"
                        + " motor_destino VARCHAR(20),"
                        + " destino VARCHAR(300),"
                        + " perfil VARCHAR(80),"
                        + " tablas INTEGER NOT NULL DEFAULT 0,"
                        + " filas BIGINT NOT NULL DEFAULT 0,"
                        + " columnas_enmascaradas INTEGER NOT NULL DEFAULT 0,"
                        + " huerfanos BIGINT NOT NULL DEFAULT 0,"
                        + " duracion_ms BIGINT NOT NULL DEFAULT 0,"
                        + " filas_por_minuto BIGINT NOT NULL DEFAULT 0,"
                        + " inicio VARCHAR(19) NOT NULL,"
                        + " fin VARCHAR(19),"
                        + " mensaje VARCHAR(1000))",
                "CREATE TABLE IF NOT EXISTS ejecucion_detalle ("
                        + " id " + id + ","
                        + " ejecucion_id INTEGER NOT NULL REFERENCES ejecucion(id),"
                        + " tabla VARCHAR(128) NOT NULL,"
                        + " filas BIGINT NOT NULL DEFAULT 0,"
                        + " columnas " + text + ","
                        + " estado VARCHAR(30) NOT NULL,"
                        + " duracion_ms BIGINT NOT NULL DEFAULT 0)",
                "CREATE TABLE IF NOT EXISTS ejecucion_log ("
                        + " id " + id + ","
                        + " ejecucion_id INTEGER NOT NULL REFERENCES ejecucion(id),"
                        + " linea VARCHAR(1000) NOT NULL)",
                "CREATE TABLE IF NOT EXISTS api_token ("
                        + " id " + id + ","
                        + " usuario VARCHAR(50) NOT NULL,"
                        + " nombre VARCHAR(80) NOT NULL,"
                        + " prefijo VARCHAR(12) NOT NULL,"
                        + " token_hash VARCHAR(64) NOT NULL UNIQUE,"
                        + " creado_en VARCHAR(19) NOT NULL,"
                        + " ultimo_uso VARCHAR(19))");
        try (Connection c = getConnection(); Statement st = c.createStatement()) {
            for (String sql : ddl) {
                st.executeUpdate(sql);
            }
            if (!c.getAutoCommit()) {
                c.commit();
            }
        }
        LOG.info("BD interna lista ({})", engine.getLabel());
    }

    public void close() {
        dataSource.close();
    }
}
