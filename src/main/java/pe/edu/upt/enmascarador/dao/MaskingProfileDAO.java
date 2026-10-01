package pe.edu.upt.enmascarador.dao;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import pe.edu.upt.enmascarador.model.MaskingProfile;
import pe.edu.upt.enmascarador.model.Technique;

/** Perfiles de enmascaramiento guardados en la BD interna (tablas perfil y perfil_regla). */
public class MaskingProfileDAO {

    private final AppDatabase db;

    public MaskingProfileDAO(AppDatabase db) {
        this.db = db;
    }

    /** Inserta los perfiles predefinidos que aún no existan. */
    public void seed(List<MaskingProfile> defaults) throws SQLException {
        try (Connection c = db.getConnection()) {
            for (MaskingProfile p : defaults) {
                try (PreparedStatement check = c.prepareStatement("SELECT id FROM perfil WHERE codigo = ?")) {
                    check.setString(1, p.getCode());
                    try (ResultSet rs = check.executeQuery()) {
                        if (rs.next()) {
                            continue;
                        }
                    }
                }
                int id;
                try (PreparedStatement ps = c.prepareStatement("INSERT INTO perfil (codigo, nombre, descripcion) VALUES (?, ?, ?)",
                        Statement.RETURN_GENERATED_KEYS)) {
                    ps.setString(1, p.getCode());
                    ps.setString(2, p.getName());
                    ps.setString(3, p.getDescription());
                    ps.executeUpdate();
                    try (ResultSet keys = ps.getGeneratedKeys()) {
                        keys.next();
                        id = keys.getInt(1);
                    }
                }
                try (PreparedStatement ps = c.prepareStatement(
                        "INSERT INTO perfil_regla (perfil_id, patron, tecnica, prioridad) VALUES (?, ?, ?, ?)")) {
                    int priority = 1;
                    for (MaskingProfile.ProfileRule r : p.getRules()) {
                        ps.setInt(1, id);
                        ps.setString(2, r.getPattern());
                        ps.setString(3, r.getTechnique().name());
                        ps.setInt(4, priority++);
                        ps.addBatch();
                    }
                    ps.executeBatch();
                }
            }
            if (!c.getAutoCommit()) {
                c.commit();
            }
        }
    }

    public List<MaskingProfile> findAll() throws SQLException {
        Map<Integer, MaskingProfile> profiles = new LinkedHashMap<>();
        try (Connection c = db.getConnection()) {
            try (PreparedStatement ps = c.prepareStatement("SELECT id, codigo, nombre, descripcion FROM perfil ORDER BY id");
                    ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    MaskingProfile p = new MaskingProfile(rs.getString("codigo"), rs.getString("nombre"), rs.getString("descripcion"));
                    p.setId(rs.getInt("id"));
                    profiles.put(p.getId(), p);
                }
            }
            try (PreparedStatement ps = c.prepareStatement(
                    "SELECT perfil_id, patron, tecnica FROM perfil_regla ORDER BY perfil_id, prioridad");
                    ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    MaskingProfile p = profiles.get(rs.getInt("perfil_id"));
                    if (p != null) {
                        p.rule(rs.getString("patron"), Technique.parse(rs.getString("tecnica")));
                    }
                }
            }
        }
        return new ArrayList<>(profiles.values());
    }

    public MaskingProfile findByCode(String code) throws SQLException {
        for (MaskingProfile p : findAll()) {
            if (p.getCode().equalsIgnoreCase(code)) {
                return p;
            }
        }
        return null;
    }
}
