package pe.edu.upt.enmascarador.model;

/** Clave foránea simple (una columna) entre dos tablas. */
public record ForeignKeyInfo(String table, String column, String refTable, String refColumn) {

    public String getTable() {
        return table;
    }

    public String getColumn() {
        return column;
    }

    public String getRefTable() {
        return refTable;
    }

    public String getRefColumn() {
        return refColumn;
    }

    public String getLabel() {
        return table + "." + column + " → " + refTable + "." + refColumn;
    }
}
