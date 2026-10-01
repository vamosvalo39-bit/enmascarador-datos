package pe.edu.upt.enmascarador.model;

import java.util.ArrayList;
import java.util.List;

/** Metadatos de una tabla del esquema origen. */
public class TableInfo {

    private final String name;
    private final List<ColumnInfo> columns = new ArrayList<>();
    private final List<ForeignKeyInfo> foreignKeys = new ArrayList<>();
    private long rowCount;

    public TableInfo(String name) {
        this.name = name;
    }

    public ColumnInfo getColumn(String columnName) {
        for (ColumnInfo c : columns) {
            if (c.getName().equalsIgnoreCase(columnName)) {
                return c;
            }
        }
        return null;
    }

    public List<String> getPrimaryKeyColumns() {
        List<String> pk = new ArrayList<>();
        for (ColumnInfo c : columns) {
            if (c.isPrimaryKey()) {
                pk.add(c.getName());
            }
        }
        return pk;
    }

    public boolean hasPrimaryKey() {
        return !getPrimaryKeyColumns().isEmpty();
    }

    public String getName() {
        return name;
    }

    public List<ColumnInfo> getColumns() {
        return columns;
    }

    public List<ForeignKeyInfo> getForeignKeys() {
        return foreignKeys;
    }

    public long getRowCount() {
        return rowCount;
    }

    public void setRowCount(long rowCount) {
        this.rowCount = rowCount;
    }
}
