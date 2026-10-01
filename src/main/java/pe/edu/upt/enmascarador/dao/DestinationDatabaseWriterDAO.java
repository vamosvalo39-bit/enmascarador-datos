package pe.edu.upt.enmascarador.dao;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Timestamp;
import java.sql.Types;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import pe.edu.upt.enmascarador.model.ColumnInfo;
import pe.edu.upt.enmascarador.model.DbEngine;
import pe.edu.upt.enmascarador.model.ForeignKeyInfo;
import pe.edu.upt.enmascarador.model.TableInfo;

/** Escritura en la BD destino: creación de tablas, vaciado, inserción por lotes y verificación de integridad. */
public class DestinationDatabaseWriterDAO {

    private final Connection conn;
    private final DbEngine engine;

    public DestinationDatabaseWriterDAO(Connection conn, DbEngine engine) {
        this.conn = conn;
        this.engine = engine;
    }

    public boolean tableExists(String table) throws SQLException {
        DatabaseMetaData md = conn.getMetaData();
        String catalog = engine == DbEngine.MYSQL ? conn.getCatalog() : null;
        String schema = engine == DbEngine.POSTGRESQL ? conn.getSchema() : null;
        for (String candidate : new String[] {table, table.toLowerCase(Locale.ROOT), table.toUpperCase(Locale.ROOT)}) {
            try (ResultSet rs = md.getTables(catalog, schema, candidate, new String[] {"TABLE"})) {
                if (rs.next()) {
                    return true;
                }
            }
        }
        return false;
    }

    /**
     * Crea la tabla en el destino replicando columnas, PK, UNIQUE y (si el padre ya existe) las FK.
     *
     * @param tablesWithFks tablas padre ya creadas: solo se declaran FK hacia ellas (evita problemas con ciclos).
     */
    public void createTable(TableInfo t, Set<String> tablesWithFks) throws SQLException {
        StringBuilder sql = new StringBuilder("CREATE TABLE ").append(engine.quote(t.getName())).append(" (\n");
        List<String> parts = new ArrayList<>();
        for (ColumnInfo c : t.getColumns()) {
            StringBuilder col = new StringBuilder("  ").append(engine.quote(c.getName())).append(' ')
                    .append(engine.columnType(c));
            if (!c.isNullable()) {
                col.append(" NOT NULL");
            }
            if (c.isUnique()) {
                col.append(" UNIQUE");
            }
            parts.add(col.toString());
        }
        List<String> pk = t.getPrimaryKeyColumns();
        if (!pk.isEmpty()) {
            StringBuilder p = new StringBuilder("  PRIMARY KEY (");
            for (int i = 0; i < pk.size(); i++) {
                p.append(i > 0 ? ", " : "").append(engine.quote(pk.get(i)));
            }
            parts.add(p.append(')').toString());
        }
        for (ForeignKeyInfo fk : t.getForeignKeys()) {
            if (tablesWithFks.contains(fk.refTable().toLowerCase(Locale.ROOT)) || fk.refTable().equalsIgnoreCase(t.getName())) {
                parts.add("  FOREIGN KEY (" + engine.quote(fk.column()) + ") REFERENCES " + engine.quote(fk.refTable())
                        + " (" + engine.quote(fk.refColumn()) + ")");
            }
        }
        sql.append(String.join(",\n", parts)).append("\n)");
        try (Statement st = conn.createStatement()) {
            st.executeUpdate(sql.toString());
        }
        conn.commit();
    }

    /** Vacía las tablas en orden inverso al de inserción (hijos primero). */
    public void truncate(List<String> tablesInInsertOrder) throws SQLException {
        try (Statement st = conn.createStatement()) {
            if (engine == DbEngine.MYSQL) {
                st.execute("SET FOREIGN_KEY_CHECKS = 0");
            }
            for (int i = tablesInInsertOrder.size() - 1; i >= 0; i--) {
                st.executeUpdate("DELETE FROM " + engine.quote(tablesInInsertOrder.get(i)));
            }
            if (engine == DbEngine.MYSQL) {
                st.execute("SET FOREIGN_KEY_CHECKS = 1");
            }
        }
        conn.commit();
    }

    /** Tipos JDBC reales de las columnas del destino, para convertir valores entre motores distintos. */
    public Map<String, Integer> columnTypes(String table) throws SQLException {
        Map<String, Integer> types = new HashMap<>();
        DatabaseMetaData md = conn.getMetaData();
        String catalog = engine == DbEngine.MYSQL ? conn.getCatalog() : null;
        String schema = engine == DbEngine.POSTGRESQL ? conn.getSchema() : null;
        for (String candidate : new String[] {table, table.toLowerCase(Locale.ROOT)}) {
            try (ResultSet rs = md.getColumns(catalog, schema, candidate, "%")) {
                while (rs.next()) {
                    String typeName = rs.getString("TYPE_NAME");
                    int type = rs.getInt("DATA_TYPE");
                    if (engine == DbEngine.SQLITE && typeName != null) {
                        String tn = typeName.toUpperCase(Locale.ROOT);
                        if (tn.startsWith("DATETIME") || tn.startsWith("TIMESTAMP") || tn.startsWith("DATE")) {
                            type = Types.VARCHAR; // en SQLite las fechas se guardan como texto ISO
                        }
                    }
                    types.put(rs.getString("COLUMN_NAME").toLowerCase(Locale.ROOT), type);
                }
            }
            if (!types.isEmpty()) {
                break;
            }
        }
        return types;
    }

    /** Inserción por lotes con sentencias parametrizadas (executeBatch). */
    public class BatchInserter implements AutoCloseable {
        private final PreparedStatement ps;
        private final int[] targetTypes;
        private int pending;

        BatchInserter(String table, List<String> columns, Map<String, Integer> destTypes) throws SQLException {
            StringBuilder cols = new StringBuilder();
            StringBuilder marks = new StringBuilder();
            targetTypes = new int[columns.size()];
            for (int i = 0; i < columns.size(); i++) {
                cols.append(i > 0 ? ", " : "").append(engine.quote(columns.get(i)));
                marks.append(i > 0 ? ", " : "").append('?');
                Integer t = destTypes.get(columns.get(i).toLowerCase(Locale.ROOT));
                targetTypes[i] = t == null ? Types.OTHER : t;
            }
            ps = conn.prepareStatement("INSERT INTO " + engine.quote(table) + " (" + cols + ") VALUES (" + marks + ")");
        }

        public void add(Object[] row) throws SQLException {
            for (int i = 0; i < row.length; i++) {
                Object v = coerce(row[i], targetTypes[i]);
                if (v == null) {
                    ps.setNull(i + 1, targetTypes[i] == Types.OTHER ? Types.VARCHAR : targetTypes[i]);
                } else {
                    ps.setObject(i + 1, v);
                }
            }
            ps.addBatch();
            pending++;
        }

        /** Ejecuta el lote pendiente y confirma la transacción. */
        public int flush() throws SQLException {
            if (pending == 0) {
                return 0;
            }
            ps.executeBatch();
            conn.commit();
            int n = pending;
            pending = 0;
            return n;
        }

        @Override
        public void close() throws SQLException {
            ps.close();
        }
    }

    public BatchInserter inserter(String table, List<String> columns) throws SQLException {
        return new BatchInserter(table, columns, columnTypes(table));
    }

    /** Convierte valores entre motores (p. ej. fechas de texto de SQLite hacia DATE de PostgreSQL). */
    Object coerce(Object v, int targetType) {
        if (v == null) {
            return null;
        }
        if (engine == DbEngine.SQLITE) {
            if (v instanceof java.sql.Date || v instanceof LocalDate) {
                return v.toString();
            }
            if (v instanceof Timestamp ts) {
                return ts.toLocalDateTime().toString().replace('T', ' ');
            }
            if (v instanceof LocalDateTime ldt) {
                return ldt.toString().replace('T', ' ');
            }
            if (v instanceof Boolean b) {
                return b ? 1 : 0;
            }
            return v;
        }
        try {
            switch (targetType) {
                case Types.BOOLEAN, Types.BIT:
                    if (v instanceof Number n) {
                        return n.intValue() != 0;
                    }
                    if (v instanceof String s) {
                        return "1".equals(s) || "true".equalsIgnoreCase(s) || "t".equalsIgnoreCase(s);
                    }
                    return v;
                case Types.DATE:
                    if (v instanceof String s && s.length() >= 10) {
                        return java.sql.Date.valueOf(s.substring(0, 10));
                    }
                    if (v instanceof Long l) {
                        return new java.sql.Date(l);
                    }
                    return v;
                case Types.TIMESTAMP:
                    if (v instanceof String s) {
                        String norm = s.replace('T', ' ');
                        return norm.length() == 10 ? Timestamp.valueOf(norm + " 00:00:00") : Timestamp.valueOf(norm);
                    }
                    if (v instanceof Long l) {
                        return new Timestamp(l);
                    }
                    return v;
                case Types.DECIMAL, Types.NUMERIC:
                    if (v instanceof String s) {
                        return new BigDecimal(s.trim());
                    }
                    return v;
                case Types.INTEGER, Types.SMALLINT, Types.TINYINT, Types.BIGINT:
                    if (v instanceof String s) {
                        return Long.parseLong(s.trim());
                    }
                    if (v instanceof Boolean b) {
                        return b ? 1 : 0;
                    }
                    return v;
                case Types.VARCHAR, Types.CHAR, Types.LONGVARCHAR, Types.NVARCHAR:
                    if (v instanceof Number || v instanceof Boolean) {
                        return v.toString();
                    }
                    return v;
                default:
                    return v;
            }
        } catch (RuntimeException e) {
            return v;
        }
    }

    /**
     * Cuenta registros huérfanos de una FK en el destino (valor no nulo sin fila padre). Debe ser 0 (RNF005).
     */
    public long countOrphans(ForeignKeyInfo fk) throws SQLException {
        String child = engine.quote(fk.table());
        String parent = engine.quote(fk.refTable());
        String col = engine.quote(fk.column());
        String ref = engine.quote(fk.refColumn());
        String sql = "SELECT COUNT(*) FROM " + child + " c WHERE c." + col + " IS NOT NULL AND NOT EXISTS (SELECT 1 FROM "
                + parent + " p WHERE p." + ref + " = c." + col + ")";
        try (Statement st = conn.createStatement(); ResultSet rs = st.executeQuery(sql)) {
            long n = rs.next() ? rs.getLong(1) : 0;
            conn.commit();
            return n;
        }
    }

    /** Desactiva temporalmente la verificación de FK en MySQL durante la carga (se verifica al final). */
    public void setForeignKeyChecks(boolean enabled) throws SQLException {
        if (engine == DbEngine.MYSQL) {
            try (Statement st = conn.createStatement()) {
                st.execute("SET FOREIGN_KEY_CHECKS = " + (enabled ? 1 : 0));
            }
        }
    }

    public void rollbackQuietly() {
        try {
            conn.rollback();
        } catch (SQLException ignored) {
            // la conexión pudo haberse perdido
        }
    }
}
