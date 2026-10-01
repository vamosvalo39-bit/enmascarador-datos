package pe.edu.upt.enmascarador.dao;

import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import pe.edu.upt.enmascarador.model.DbEngine;

/** Lectura de la BD origen (solo SELECT). Las consultas usan identificadores escapados según el motor. */
public class SourceDatabaseReaderDAO {

    /** Recibe cada fila leída del origen. */
    @FunctionalInterface
    public interface RowHandler {
        void handle(Object[] row) throws SQLException;
    }

    private final Connection conn;
    private final DbEngine engine;

    public SourceDatabaseReaderDAO(Connection conn, DbEngine engine) {
        this.conn = conn;
        this.engine = engine;
    }

    public long countRows(String table) throws SQLException {
        try (Statement st = conn.createStatement();
                ResultSet rs = st.executeQuery("SELECT COUNT(*) FROM " + engine.quote(table))) {
            return rs.next() ? rs.getLong(1) : 0;
        }
    }

    private String selectList(List<String> columns) {
        StringBuilder sb = new StringBuilder();
        for (String c : columns) {
            if (sb.length() > 0) {
                sb.append(", ");
            }
            sb.append(engine.quote(c));
        }
        return sb.toString();
    }

    /** Recorre todas las filas de la tabla leyendo por bloques (fetch size) para no agotar la memoria. */
    public void streamRows(String table, List<String> columns, int fetchSize, RowHandler handler) throws SQLException {
        String sql = "SELECT " + selectList(columns) + " FROM " + engine.quote(table);
        try (Statement st = conn.createStatement(ResultSet.TYPE_FORWARD_ONLY, ResultSet.CONCUR_READ_ONLY)) {
            st.setFetchSize(fetchSize);
            try (ResultSet rs = st.executeQuery(sql)) {
                int n = columns.size();
                while (rs.next()) {
                    Object[] row = new Object[n];
                    for (int i = 0; i < n; i++) {
                        row[i] = rs.getObject(i + 1);
                    }
                    handler.handle(row);
                }
            }
        }
    }

    /** Muestra aleatoria de filas para el Dry Run (RF012). */
    public List<Object[]> sampleRows(String table, List<String> columns, int limit) throws SQLException {
        String sql = "SELECT " + selectList(columns) + " FROM " + engine.quote(table)
                + " ORDER BY " + engine.randomFunction() + " LIMIT " + Math.max(1, limit);
        List<Object[]> rows = new ArrayList<>();
        try (Statement st = conn.createStatement(); ResultSet rs = st.executeQuery(sql)) {
            int n = columns.size();
            while (rs.next()) {
                Object[] row = new Object[n];
                for (int i = 0; i < n; i++) {
                    row[i] = rs.getObject(i + 1);
                }
                rows.add(row);
            }
        }
        return rows;
    }

    /** Valores no nulos de una columna como texto, para la detección por contenido. */
    public List<String> sampleColumnValues(String table, String column, int limit) throws SQLException {
        String c = engine.quote(column);
        String sql = "SELECT " + c + " FROM " + engine.quote(table) + " WHERE " + c + " IS NOT NULL LIMIT " + limit;
        List<String> values = new ArrayList<>();
        try (Statement st = conn.createStatement(); ResultSet rs = st.executeQuery(sql)) {
            while (rs.next()) {
                Object v = rs.getObject(1);
                if (v != null) {
                    values.add(v.toString());
                }
            }
        }
        return values;
    }

    /** Todos los valores de una columna (incluidos NULL), para la técnica de mezcla. */
    public List<Object> readColumnValues(String table, String column) throws SQLException {
        String sql = "SELECT " + engine.quote(column) + " FROM " + engine.quote(table);
        List<Object> values = new ArrayList<>();
        try (Statement st = conn.createStatement(ResultSet.TYPE_FORWARD_ONLY, ResultSet.CONCUR_READ_ONLY)) {
            st.setFetchSize(1000);
            try (ResultSet rs = st.executeQuery(sql)) {
                while (rs.next()) {
                    values.add(rs.getObject(1));
                }
            }
        }
        return values;
    }
}
