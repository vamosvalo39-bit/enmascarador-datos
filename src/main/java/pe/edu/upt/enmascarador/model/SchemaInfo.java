package pe.edu.upt.enmascarador.model;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Resultado de inspeccionar el esquema de la BD origen. */
public class SchemaInfo {

    private final DbEngine engine;
    private final String productName;
    private final Map<String, TableInfo> tables = new LinkedHashMap<>();
    private final List<String> warnings = new ArrayList<>();

    public SchemaInfo(DbEngine engine, String productName) {
        this.engine = engine;
        this.productName = productName;
    }

    public TableInfo getTable(String name) {
        TableInfo t = tables.get(name);
        if (t != null) {
            return t;
        }
        for (TableInfo ti : tables.values()) {
            if (ti.getName().equalsIgnoreCase(name)) {
                return ti;
            }
        }
        return null;
    }

    public List<ForeignKeyInfo> getAllForeignKeys() {
        List<ForeignKeyInfo> all = new ArrayList<>();
        for (TableInfo t : tables.values()) {
            all.addAll(t.getForeignKeys());
        }
        return all;
    }

    public long getTotalRows() {
        long total = 0;
        for (TableInfo t : tables.values()) {
            total += t.getRowCount();
        }
        return total;
    }

    public DbEngine getEngine() {
        return engine;
    }

    public String getProductName() {
        return productName;
    }

    public Map<String, TableInfo> getTables() {
        return tables;
    }

    public List<TableInfo> getTableList() {
        return new ArrayList<>(tables.values());
    }

    public List<String> getWarnings() {
        return warnings;
    }
}
