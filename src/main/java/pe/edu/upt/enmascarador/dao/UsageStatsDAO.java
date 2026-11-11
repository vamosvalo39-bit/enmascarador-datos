package pe.edu.upt.enmascarador.dao;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import pe.edu.upt.enmascarador.model.Technique;
import pe.edu.upt.enmascarador.model.UsageStats;

/**
 * Consultas de utilización sobre el historial de la BD interna (tablas {@code ejecucion}, {@code ejecucion_detalle}
 * y {@code usuario}). El SQL es portable entre SQLite, PostgreSQL y MySQL: las fechas se guardan como texto
 * {@code yyyy-MM-dd HH:mm:ss}, así que el día es {@code SUBSTR(inicio, 1, 10)} y el periodo se filtra por comparación de texto.
 */
public class UsageStatsDAO {

    private static final DateTimeFormatter DAY = DateTimeFormatter.ISO_LOCAL_DATE;

    private final AppDatabase db;

    public UsageStatsDAO(AppDatabase db) {
        this.db = db;
    }

    /** Calcula las estadísticas de los últimos {@code days} días (incluido hoy). */
    public UsageStats load(int days) throws SQLException {
        LocalDate today = LocalDate.now();
        LocalDate first = today.minusDays(days - 1L);
        String from = first.format(DAY) + " 00:00:00";
        UsageStats st = new UsageStats();
        st.setDays(days);
        st.setFrom(first.format(DAY));
        st.setGeneratedAt(LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")));
        try (Connection c = db.getConnection()) {
            kpis(c, from, st);
            byDay(c, from, first, today, st);
            grouped(c, "SELECT COALESCE(motor_origen, 'Desconocido'), COUNT(*) FROM ejecucion WHERE inicio >= ?"
                    + " GROUP BY motor_origen ORDER BY COUNT(*) DESC", from, st, "byEngine");
            grouped(c, "SELECT COALESCE(perfil, 'Sin perfil'), COUNT(*) FROM ejecucion WHERE inicio >= ?"
                    + " GROUP BY perfil ORDER BY COUNT(*) DESC", from, st, "byProfile");
            byTechnique(c, from, st);
            byUser(c, from, st);
            topTables(c, from, st);
        }
        return st;
    }

    private void kpis(Connection c, String from, UsageStats st) throws SQLException {
        String sql = "SELECT COUNT(*),"
                + " COALESCE(SUM(CASE WHEN modo = 'DRY_RUN' THEN 1 ELSE 0 END), 0),"
                + " COALESCE(SUM(CASE WHEN modo = 'EJECUCION' THEN 1 ELSE 0 END), 0),"
                + " COALESCE(SUM(CASE WHEN estado = 'ERROR' THEN 1 ELSE 0 END), 0),"
                + " COALESCE(SUM(CASE WHEN modo = 'EJECUCION' AND estado = 'COMPLETADO' THEN filas ELSE 0 END), 0),"
                + " COALESCE(SUM(CASE WHEN modo = 'EJECUCION' THEN huerfanos ELSE 0 END), 0),"
                + " COALESCE(AVG(CASE WHEN modo = 'EJECUCION' AND estado = 'COMPLETADO' THEN filas_por_minuto END), 0),"
                + " COUNT(DISTINCT usuario)"
                + " FROM ejecucion WHERE inicio >= ?";
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setString(1, from);
            try (ResultSet rs = ps.executeQuery()) {
                rs.next();
                long total = rs.getLong(1);
                long errors = rs.getLong(4);
                Map<String, Object> k = st.getKpis();
                k.put("ejecuciones", total);
                k.put("dryRuns", rs.getLong(2));
                k.put("definitivas", rs.getLong(3));
                k.put("errores", errors);
                k.put("filasEnmascaradas", rs.getLong(5));
                k.put("huerfanos", rs.getLong(6));
                k.put("filasPorMinuto", Math.round(rs.getDouble(7)));
                k.put("usuariosActivos", rs.getLong(8));
                k.put("tasaExito", total == 0 ? 100.0 : Math.round(1000.0 * (total - errors) / total) / 10.0);
            }
        }
    }

    private void byDay(Connection c, String from, LocalDate first, LocalDate today, UsageStats st) throws SQLException {
        Map<String, long[]> days = new TreeMap<>();
        for (LocalDate d = first; !d.isAfter(today); d = d.plusDays(1)) {
            days.put(d.format(DAY), new long[4]);
        }
        String sql = "SELECT SUBSTR(inicio, 1, 10), modo, estado, COUNT(*), COALESCE(SUM(filas), 0) FROM ejecucion"
                + " WHERE inicio >= ? GROUP BY SUBSTR(inicio, 1, 10), modo, estado";
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setString(1, from);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    long[] v = days.get(rs.getString(1));
                    if (v == null) {
                        continue;
                    }
                    long n = rs.getLong(4);
                    if ("ERROR".equals(rs.getString(3))) {
                        v[2] += n;
                    } else if ("DRY_RUN".equals(rs.getString(2))) {
                        v[0] += n;
                    } else {
                        v[1] += n;
                    }
                    v[3] += rs.getLong(5);
                }
            }
        }
        days.forEach((day, v) -> {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("fecha", day);
            row.put("dryRuns", v[0]);
            row.put("definitivas", v[1]);
            row.put("errores", v[2]);
            row.put("filas", v[3]);
            st.getByDay().add(row);
        });
    }

    private void grouped(Connection c, String sql, String from, UsageStats st, String target) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setString(1, from);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    Map<String, Object> row = new LinkedHashMap<>();
                    row.put("nombre", rs.getString(1));
                    row.put("ejecuciones", rs.getLong(2));
                    ("byEngine".equals(target) ? st.getByEngine() : st.getByProfile()).add(row);
                }
            }
        }
    }

    /** Cuenta columnas enmascaradas por familia de técnica a partir del resumen «columna:TECNICA; …» de cada tabla. */
    private void byTechnique(Connection c, String from, UsageStats st) throws SQLException {
        Map<String, Long> counts = new LinkedHashMap<>();
        for (Technique.Family f : Technique.Family.values()) {
            if (f != Technique.Family.NINGUNA) {
                counts.put(f.getLabel(), 0L);
            }
        }
        String sql = "SELECT d.columnas FROM ejecucion_detalle d JOIN ejecucion e ON e.id = d.ejecucion_id WHERE e.inicio >= ?";
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setString(1, from);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    String cols = rs.getString(1);
                    if (cols == null || cols.isBlank()) {
                        continue;
                    }
                    for (String part : cols.split(";")) {
                        int colon = part.lastIndexOf(':');
                        if (colon < 0) {
                            continue;
                        }
                        try {
                            Technique t = Technique.valueOf(part.substring(colon + 1).trim().toUpperCase(Locale.ROOT));
                            if (t.getFamily() != Technique.Family.NINGUNA) {
                                counts.merge(t.getFamily().getLabel(), 1L, Long::sum);
                            }
                        } catch (IllegalArgumentException ignored) {
                            // técnica desconocida en un historial antiguo: se omite
                        }
                    }
                }
            }
        }
        counts.forEach((name, n) -> {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("nombre", name);
            row.put("columnas", n);
            st.getByTechnique().add(row);
        });
    }

    private void byUser(Connection c, String from, UsageStats st) throws SQLException {
        String sql = "SELECT u.username, u.rol, COUNT(e.id), COALESCE(SUM(e.filas), 0), MAX(e.inicio), u.ultimo_acceso"
                + " FROM usuario u LEFT JOIN ejecucion e ON e.usuario = u.username AND e.inicio >= ?"
                + " GROUP BY u.username, u.rol, u.ultimo_acceso ORDER BY COUNT(e.id) DESC, u.username";
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setString(1, from);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    Map<String, Object> row = new LinkedHashMap<>();
                    row.put("username", rs.getString(1));
                    row.put("rol", rs.getString(2));
                    row.put("ejecuciones", rs.getLong(3));
                    row.put("filas", rs.getLong(4));
                    row.put("ultimaEjecucion", rs.getString(5));
                    row.put("ultimoAcceso", rs.getString(6));
                    st.getByUser().add(row);
                }
            }
        }
    }

    private void topTables(Connection c, String from, UsageStats st) throws SQLException {
        String sql = "SELECT d.tabla, COUNT(*), COALESCE(SUM(d.filas), 0) FROM ejecucion_detalle d"
                + " JOIN ejecucion e ON e.id = d.ejecucion_id WHERE e.inicio >= ?"
                + " GROUP BY d.tabla ORDER BY COUNT(*) DESC, d.tabla LIMIT 8";
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setString(1, from);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    Map<String, Object> row = new LinkedHashMap<>();
                    row.put("tabla", rs.getString(1));
                    row.put("veces", rs.getLong(2));
                    row.put("filas", rs.getLong(3));
                    st.getTopTables().add(row);
                }
            }
        }
    }
}
