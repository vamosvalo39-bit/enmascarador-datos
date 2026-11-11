package pe.edu.upt.enmascarador.model;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;

/**
 * Parámetros de conexión JDBC (RF003). Se guardan solo en la sesión HTTP del usuario: las credenciales de BD
 * nunca se persisten en la BD interna ni se escriben en los logs.
 */
public class ConnectionProfile {

    /** Tipo de conexión: BD demo, archivo SQLite subido, SQLite generada o servidor MySQL / PostgreSQL. */
    public enum Kind {
        DEMO("BD demo FinanTech (SQLite)"),
        UPLOAD("Archivo SQLite subido"),
        SQLITE_OUTPUT("Nueva BD SQLite generada"),
        SERVER("Servidor de BD");

        private final String label;

        Kind(String label) {
            this.label = label;
        }

        public String getLabel() {
            return label;
        }
    }

    private Kind kind = Kind.SERVER;
    private DbEngine engine;
    private String host;
    private int port;
    private String database;
    private String schema;
    private String user;
    private transient String password;
    private String extraParams;
    private Path sqliteFile;
    private String originalFileName;

    public static ConnectionProfile sqlite(Kind kind, Path file, String originalName) {
        ConnectionProfile p = new ConnectionProfile();
        p.kind = kind;
        p.engine = DbEngine.SQLITE;
        p.sqliteFile = file;
        p.originalFileName = originalName;
        return p;
    }

    public String toJdbcUrl() {
        switch (engine) {
            case SQLITE:
                return "jdbc:sqlite:" + sqliteFile.toAbsolutePath().toString().replace('\\', '/');
            case POSTGRESQL: {
                StringBuilder sb = new StringBuilder("jdbc:postgresql://").append(host).append(':').append(port)
                        .append('/').append(database).append("?stringtype=unspecified");
                if (schema != null && !schema.isBlank()) {
                    sb.append("&currentSchema=").append(URLEncoder.encode(schema, StandardCharsets.UTF_8));
                }
                appendExtra(sb, '&');
                return sb.toString();
            }
            case MYSQL:
            default: {
                StringBuilder sb = new StringBuilder("jdbc:mariadb://").append(host).append(':').append(port)
                        .append('/').append(database);
                appendExtra(sb, '?');
                return sb.toString();
            }
        }
    }

    private void appendExtra(StringBuilder sb, char firstSeparator) {
        if (extraParams != null && !extraParams.isBlank()) {
            String extra = extraParams.trim();
            if (extra.startsWith("?") || extra.startsWith("&")) {
                extra = extra.substring(1);
            }
            sb.append(sb.indexOf("?") >= 0 ? '&' : firstSeparator).append(extra);
        }
    }

    /** Descripción sin credenciales, apta para pantallas, historial y logs. */
    public String describe() {
        if (engine == DbEngine.SQLITE) {
            String name = originalFileName != null ? originalFileName
                    : (sqliteFile != null ? sqliteFile.getFileName().toString() : "?");
            return kind.getLabel() + ": " + name;
        }
        return engine.getLabel() + " " + (user != null ? user + "@" : "") + host + ":" + port + "/" + database
                + (schema != null && !schema.isBlank() ? " (esquema " + schema + ")" : "");
    }

    /** Identidad física de la BD, usada para impedir que origen y destino sean la misma base. */
    public String identity() {
        if (engine == DbEngine.SQLITE) {
            return "sqlite:" + sqliteFile.toAbsolutePath().normalize().toString().toLowerCase();
        }
        return engine + ":" + host.toLowerCase() + ":" + port + "/" + database.toLowerCase()
                + "/" + (schema == null ? "" : schema.toLowerCase());
    }

    public Kind getKind() {
        return kind;
    }

    public void setKind(Kind kind) {
        this.kind = kind;
    }

    public DbEngine getEngine() {
        return engine;
    }

    public void setEngine(DbEngine engine) {
        this.engine = engine;
    }

    public String getHost() {
        return host;
    }

    public void setHost(String host) {
        this.host = host;
    }

    public int getPort() {
        return port;
    }

    public void setPort(int port) {
        this.port = port;
    }

    public String getDatabase() {
        return database;
    }

    public void setDatabase(String database) {
        this.database = database;
    }

    public String getSchema() {
        return schema;
    }

    public void setSchema(String schema) {
        this.schema = schema;
    }

    public String getUser() {
        return user;
    }

    public void setUser(String user) {
        this.user = user;
    }

    public String getPassword() {
        return password;
    }

    public void setPassword(String password) {
        this.password = password;
    }

    public String getExtraParams() {
        return extraParams;
    }

    public void setExtraParams(String extraParams) {
        this.extraParams = extraParams;
    }

    public Path getSqliteFile() {
        return sqliteFile;
    }

    public void setSqliteFile(Path sqliteFile) {
        this.sqliteFile = sqliteFile;
    }

    public String getOriginalFileName() {
        return originalFileName;
    }

    public void setOriginalFileName(String originalFileName) {
        this.originalFileName = originalFileName;
    }

    public String getDescription() {
        return describe();
    }
}
