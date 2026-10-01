package pe.edu.upt.enmascarador.model;

import java.sql.Types;

/** Metadatos de una columna obtenidos de DatabaseMetaData. */
public class ColumnInfo {

    private String name;
    private int jdbcType;
    private String typeName;
    private int size;
    private int decimalDigits;
    private boolean nullable = true;
    private boolean primaryKey;
    private boolean unique;
    private boolean autoIncrement;
    private String referencesTable;
    private String referencesColumn;
    private boolean referencedByOthers;

    public ColumnInfo() {
    }

    public ColumnInfo(String name, int jdbcType, String typeName, int size) {
        this.name = name;
        this.jdbcType = jdbcType;
        this.typeName = typeName;
        this.size = size;
    }

    public boolean isForeignKey() {
        return referencesTable != null;
    }

    /** Columna que participa en una restricción de integridad (PK, UNIQUE o FK, en cualquiera de sus extremos). */
    public boolean isKeyColumn() {
        return primaryKey || unique || isForeignKey() || referencedByOthers;
    }

    public boolean isNumeric() {
        return switch (jdbcType) {
            case Types.TINYINT, Types.SMALLINT, Types.INTEGER, Types.BIGINT, Types.DECIMAL, Types.NUMERIC,
                    Types.REAL, Types.FLOAT, Types.DOUBLE -> true;
            default -> false;
        };
    }

    public boolean isIntegral() {
        return switch (jdbcType) {
            case Types.TINYINT, Types.SMALLINT, Types.INTEGER, Types.BIGINT -> true;
            default -> false;
        };
    }

    public boolean isTemporal() {
        String t = typeName == null ? "" : typeName.toUpperCase();
        return jdbcType == Types.DATE || jdbcType == Types.TIMESTAMP || jdbcType == Types.TIMESTAMP_WITH_TIMEZONE
                || t.startsWith("DATE") || t.startsWith("TIMESTAMP");
    }

    public boolean isText() {
        return switch (jdbcType) {
            case Types.CHAR, Types.VARCHAR, Types.NCHAR, Types.NVARCHAR, Types.LONGVARCHAR, Types.LONGNVARCHAR,
                    Types.CLOB, Types.NCLOB -> true;
            default -> false;
        };
    }

    public boolean isBinary() {
        return switch (jdbcType) {
            case Types.BLOB, Types.BINARY, Types.VARBINARY, Types.LONGVARBINARY -> true;
            default -> false;
        };
    }

    /** Descripción corta del tipo para mostrar en pantalla. */
    public String getTypeLabel() {
        String t = typeName == null ? "?" : typeName.toUpperCase();
        if (isText() && size > 0 && size < 100000 && !t.contains("(") && !t.equals("TEXT")) {
            return t + "(" + size + ")";
        }
        return t;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public int getJdbcType() {
        return jdbcType;
    }

    public void setJdbcType(int jdbcType) {
        this.jdbcType = jdbcType;
    }

    public String getTypeName() {
        return typeName;
    }

    public void setTypeName(String typeName) {
        this.typeName = typeName;
    }

    public int getSize() {
        return size;
    }

    public void setSize(int size) {
        this.size = size;
    }

    public int getDecimalDigits() {
        return decimalDigits;
    }

    public void setDecimalDigits(int decimalDigits) {
        this.decimalDigits = decimalDigits;
    }

    public boolean isNullable() {
        return nullable;
    }

    public void setNullable(boolean nullable) {
        this.nullable = nullable;
    }

    public boolean isPrimaryKey() {
        return primaryKey;
    }

    public void setPrimaryKey(boolean primaryKey) {
        this.primaryKey = primaryKey;
    }

    public boolean isUnique() {
        return unique;
    }

    public void setUnique(boolean unique) {
        this.unique = unique;
    }

    public boolean isAutoIncrement() {
        return autoIncrement;
    }

    public void setAutoIncrement(boolean autoIncrement) {
        this.autoIncrement = autoIncrement;
    }

    public String getReferencesTable() {
        return referencesTable;
    }

    public void setReferencesTable(String referencesTable) {
        this.referencesTable = referencesTable;
    }

    public String getReferencesColumn() {
        return referencesColumn;
    }

    public void setReferencesColumn(String referencesColumn) {
        this.referencesColumn = referencesColumn;
    }

    public boolean isReferencedByOthers() {
        return referencedByOthers;
    }

    public void setReferencedByOthers(boolean referencedByOthers) {
        this.referencedByOthers = referencedByOthers;
    }
}
