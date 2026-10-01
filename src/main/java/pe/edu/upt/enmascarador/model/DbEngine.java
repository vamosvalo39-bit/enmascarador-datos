package pe.edu.upt.enmascarador.model;

import java.sql.Types;

/** Motores soportados y diferencias de dialecto SQL entre ellos. */
public enum DbEngine {
    SQLITE("SQLite", 0),
    MYSQL("MySQL / MariaDB", 3306),
    POSTGRESQL("PostgreSQL", 5432);

    private final String label;
    private final int defaultPort;

    DbEngine(String label, int defaultPort) {
        this.label = label;
        this.defaultPort = defaultPort;
    }

    public String getLabel() {
        return label;
    }

    public int getDefaultPort() {
        return defaultPort;
    }

    public String getName() {
        return name();
    }

    public static DbEngine fromJdbcUrl(String url) {
        if (url.startsWith("jdbc:sqlite:")) {
            return SQLITE;
        }
        if (url.startsWith("jdbc:postgresql:")) {
            return POSTGRESQL;
        }
        return MYSQL;
    }

    /** Escapa un identificador (tabla o columna) según el motor. */
    public String quote(String identifier) {
        if (this == MYSQL) {
            return "`" + identifier.replace("`", "``") + "`";
        }
        return "\"" + identifier.replace("\"", "\"\"") + "\"";
    }

    public String randomFunction() {
        return this == MYSQL ? "RAND()" : "RANDOM()";
    }

    /** Traduce un tipo JDBC del origen a un tipo de columna del motor destino. */
    public String columnType(ColumnInfo c) {
        int size = c.getSize();
        boolean indexed = c.isPrimaryKey() || c.isUnique() || c.isForeignKey() || c.isReferencedByOthers();
        switch (c.getJdbcType()) {
            case Types.TINYINT, Types.SMALLINT, Types.INTEGER:
                return "INTEGER";
            case Types.BIGINT:
                return this == SQLITE ? "INTEGER" : "BIGINT";
            case Types.DECIMAL, Types.NUMERIC: {
                int p = size > 0 && size <= 65 ? size : 18;
                int s = Math.max(0, Math.min(c.getDecimalDigits(), p));
                return this == SQLITE ? "NUMERIC(" + p + "," + s + ")" : "DECIMAL(" + p + "," + s + ")";
            }
            case Types.REAL, Types.FLOAT, Types.DOUBLE:
                return switch (this) {
                    case SQLITE -> "REAL";
                    case MYSQL -> "DOUBLE";
                    case POSTGRESQL -> "DOUBLE PRECISION";
                };
            case Types.BOOLEAN, Types.BIT:
                return this == SQLITE ? "INTEGER" : "BOOLEAN";
            case Types.DATE:
                return "DATE";
            case Types.TIME:
                return "TIME";
            case Types.TIMESTAMP, Types.TIMESTAMP_WITH_TIMEZONE:
                return this == MYSQL ? "DATETIME" : "TIMESTAMP";
            case Types.CHAR, Types.NCHAR:
                return size > 0 && size <= 255 ? "CHAR(" + size + ")" : "TEXT";
            case Types.VARCHAR, Types.NVARCHAR:
                if (size > 0 && size <= 4000) {
                    return "VARCHAR(" + size + ")";
                }
                return this == MYSQL && indexed ? "VARCHAR(255)" : "TEXT";
            case Types.BLOB, Types.BINARY, Types.VARBINARY, Types.LONGVARBINARY:
                return switch (this) {
                    case SQLITE -> "BLOB";
                    case MYSQL -> "LONGBLOB";
                    case POSTGRESQL -> "BYTEA";
                };
            default:
                return this == MYSQL && indexed ? "VARCHAR(255)" : "TEXT";
        }
    }
}
