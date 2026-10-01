package pe.edu.upt.enmascarador.dao;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import pe.edu.upt.enmascarador.model.ExecutionDetail;
import pe.edu.upt.enmascarador.model.ExecutionRecord;

/**
 * Historial de auditoría (RF014/RF015): ejecuciones, detalle por tabla y líneas de log. Solo metadatos: no se
 * almacenan valores originales ni enmascarados, ni la semilla, ni credenciales.
 */
public class AuditExecutionLogDAO {

    private final AppDatabase db;

    public AuditExecutionLogDAO(AppDatabase db) {
        this.db = db;
    }

    public int insert(ExecutionRecord r) throws SQLException {
        String sql = "INSERT INTO ejecucion (usuario, modo, estado, motor_origen, origen, motor_destino, destino, perfil, tablas, filas,"
                + " columnas_enmascaradas, huerfanos, duracion_ms, filas_por_minuto, inicio, fin, mensaje)"
                + " VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)";
        try (Connection c = db.getConnection()) {
            int id;
            try (PreparedStatement ps = c.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
                ps.setString(1, r.getUsername());
                ps.setString(2, r.getMode());
                ps.setString(3, r.getStatus());
                ps.setString(4, r.getSourceEngine());
                ps.setString(5, truncate(r.getSource(), 300));
                ps.setString(6, r.getDestinationEngine());
                ps.setString(7, truncate(r.getDestination(), 300));
                ps.setString(8, r.getProfile());
                ps.setInt(9, r.getTables());
                ps.setLong(10, r.getRows());
                ps.setInt(11, r.getMaskedColumns());
                ps.setLong(12, r.getOrphans());
                ps.setLong(13, r.getDurationMillis());
                ps.setLong(14, r.getRowsPerMinute());
                ps.setString(15, r.getStartedAt());
                ps.setString(16, r.getFinishedAt());
                ps.setString(17, truncate(r.getMessage(), 1000));
                ps.executeUpdate();
                try (ResultSet keys = ps.getGeneratedKeys()) {
                    keys.next();
                    id = keys.getInt(1);
                }
            }
            try (PreparedStatement ps = c.prepareStatement(
                    "INSERT INTO ejecucion_detalle (ejecucion_id, tabla, filas, columnas, estado, duracion_ms) VALUES (?, ?, ?, ?, ?, ?)")) {
                for (ExecutionDetail d : r.getDetails()) {
                    ps.setInt(1, id);
                    ps.setString(2, d.getTable());
                    ps.setLong(3, d.getRows());
                    ps.setString(4, d.getColumns());
                    ps.setString(5, d.getStatus());
                    ps.setLong(6, d.getMillis());
                    ps.addBatch();
                }
                ps.executeBatch();
            }
            try (PreparedStatement ps = c.prepareStatement("INSERT INTO ejecucion_log (ejecucion_id, linea) VALUES (?, ?)")) {
                for (String line : r.getLogLines()) {
                    ps.setInt(1, id);
                    ps.setString(2, truncate(line, 1000));
                    ps.addBatch();
                }
                ps.executeBatch();
            }
            if (!c.getAutoCommit()) {
                c.commit();
            }
            return id;
        }
    }

    private static String truncate(String s, int max) {
        return s == null || s.length() <= max ? s : s.substring(0, max);
    }

    private static ExecutionRecord map(ResultSet rs) throws SQLException {
        ExecutionRecord r = new ExecutionRecord();
        r.setId(rs.getInt("id"));
        r.setUsername(rs.getString("usuario"));
        r.setMode(rs.getString("modo"));
        r.setStatus(rs.getString("estado"));
        r.setSourceEngine(rs.getString("motor_origen"));
        r.setSource(rs.getString("origen"));
        r.setDestinationEngine(rs.getString("motor_destino"));
        r.setDestination(rs.getString("destino"));
        r.setProfile(rs.getString("perfil"));
        r.setTables(rs.getInt("tablas"));
        r.setRows(rs.getLong("filas"));
        r.setMaskedColumns(rs.getInt("columnas_enmascaradas"));
        r.setOrphans(rs.getLong("huerfanos"));
        r.setDurationMillis(rs.getLong("duracion_ms"));
        r.setRowsPerMinute(rs.getLong("filas_por_minuto"));
        r.setStartedAt(rs.getString("inicio"));
        r.setFinishedAt(rs.getString("fin"));
        r.setMessage(rs.getString("mensaje"));
        return r;
    }

    /** Historial filtrable por usuario, modo y estado (filtros vacíos = sin filtro). */
    public List<ExecutionRecord> search(String user, String mode, String status, int limit) throws SQLException {
        StringBuilder sql = new StringBuilder("SELECT * FROM ejecucion WHERE 1 = 1");
        List<String> params = new ArrayList<>();
        if (user != null && !user.isBlank()) {
            sql.append(" AND usuario = ?");
            params.add(user.trim());
        }
        if (mode != null && !mode.isBlank()) {
            sql.append(" AND modo = ?");
            params.add(mode);
        }
        if (status != null && !status.isBlank()) {
            sql.append(" AND estado = ?");
            params.add(status);
        }
        sql.append(" ORDER BY id DESC LIMIT ").append(Math.max(1, Math.min(limit, 1000)));
        List<ExecutionRecord> list = new ArrayList<>();
        try (Connection c = db.getConnection(); PreparedStatement ps = c.prepareStatement(sql.toString())) {
            for (int i = 0; i < params.size(); i++) {
                ps.setString(i + 1, params.get(i));
            }
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    list.add(map(rs));
                }
            }
        }
        return list;
    }

    public ExecutionRecord findById(int id) throws SQLException {
        try (Connection c = db.getConnection()) {
            ExecutionRecord r;
            try (PreparedStatement ps = c.prepareStatement("SELECT * FROM ejecucion WHERE id = ?")) {
                ps.setInt(1, id);
                try (ResultSet rs = ps.executeQuery()) {
                    if (!rs.next()) {
                        return null;
                    }
                    r = map(rs);
                }
            }
            try (PreparedStatement ps = c.prepareStatement(
                    "SELECT tabla, filas, columnas, estado, duracion_ms FROM ejecucion_detalle WHERE ejecucion_id = ? ORDER BY id")) {
                ps.setInt(1, id);
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        r.getDetails().add(new ExecutionDetail(rs.getString(1), rs.getLong(2), rs.getString(3), rs.getString(4), rs.getLong(5)));
                    }
                }
            }
            try (PreparedStatement ps = c.prepareStatement("SELECT linea FROM ejecucion_log WHERE ejecucion_id = ? ORDER BY id")) {
                ps.setInt(1, id);
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        r.getLogLines().add(rs.getString(1));
                    }
                }
            }
            return r;
        }
    }

    /** Totales para el panel principal: [ejecuciones, filas procesadas, ejecuciones definitivas]. */
    public long[] totals() throws SQLException {
        try (Connection c = db.getConnection();
                PreparedStatement ps = c.prepareStatement("SELECT COUNT(*), COALESCE(SUM(filas), 0),"
                        + " COALESCE(SUM(CASE WHEN modo = 'EJECUCION' AND estado = 'COMPLETADO' THEN 1 ELSE 0 END), 0) FROM ejecucion");
                ResultSet rs = ps.executeQuery()) {
            rs.next();
            return new long[] {rs.getLong(1), rs.getLong(2), rs.getLong(3)};
        }
    }
}
