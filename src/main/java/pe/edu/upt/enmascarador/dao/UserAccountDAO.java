package pe.edu.upt.enmascarador.dao;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import pe.edu.upt.enmascarador.model.RoleEnum;
import pe.edu.upt.enmascarador.model.User;

/** Acceso a la tabla usuario. Todas las consultas son parametrizadas. */
public class UserAccountDAO {

    private final AppDatabase db;

    public UserAccountDAO(AppDatabase db) {
        this.db = db;
    }

    private static User map(ResultSet rs) throws SQLException {
        User u = new User();
        u.setId(rs.getInt("id"));
        u.setUsername(rs.getString("username"));
        u.setFullName(rs.getString("nombre_completo"));
        u.setPasswordHash(rs.getString("password_hash"));
        u.setRole(RoleEnum.valueOf(rs.getString("rol")));
        u.setActive(rs.getInt("activo") == 1);
        u.setCreatedAt(rs.getString("creado_en"));
        u.setLastLogin(rs.getString("ultimo_acceso"));
        return u;
    }

    public User findByUsername(String username) throws SQLException {
        try (Connection c = db.getConnection();
                PreparedStatement ps = c.prepareStatement("SELECT * FROM usuario WHERE username = ?")) {
            ps.setString(1, username);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? map(rs) : null;
            }
        }
    }

    public User findById(int id) throws SQLException {
        try (Connection c = db.getConnection();
                PreparedStatement ps = c.prepareStatement("SELECT * FROM usuario WHERE id = ?")) {
            ps.setInt(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? map(rs) : null;
            }
        }
    }

    public List<User> findAll() throws SQLException {
        List<User> users = new ArrayList<>();
        try (Connection c = db.getConnection();
                PreparedStatement ps = c.prepareStatement("SELECT * FROM usuario ORDER BY username");
                ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                users.add(map(rs));
            }
        }
        return users;
    }

    public int count() throws SQLException {
        try (Connection c = db.getConnection();
                PreparedStatement ps = c.prepareStatement("SELECT COUNT(*) FROM usuario");
                ResultSet rs = ps.executeQuery()) {
            return rs.next() ? rs.getInt(1) : 0;
        }
    }

    public void create(String username, String fullName, String rawPassword, RoleEnum role) throws SQLException {
        try (Connection c = db.getConnection();
                PreparedStatement ps = c.prepareStatement("INSERT INTO usuario (username, nombre_completo, password_hash, rol, activo, creado_en)"
                        + " VALUES (?, ?, ?, ?, 1, ?)")) {
            ps.setString(1, username);
            ps.setString(2, fullName);
            ps.setString(3, User.hashPassword(rawPassword));
            ps.setString(4, role.name());
            ps.setString(5, AppDatabase.now());
            ps.executeUpdate();
        }
    }

    public void updatePassword(int userId, String rawPassword) throws SQLException {
        try (Connection c = db.getConnection();
                PreparedStatement ps = c.prepareStatement("UPDATE usuario SET password_hash = ? WHERE id = ?")) {
            ps.setString(1, User.hashPassword(rawPassword));
            ps.setInt(2, userId);
            ps.executeUpdate();
        }
    }

    public void updateRoleAndStatus(int userId, RoleEnum role, boolean active) throws SQLException {
        try (Connection c = db.getConnection();
                PreparedStatement ps = c.prepareStatement("UPDATE usuario SET rol = ?, activo = ? WHERE id = ?")) {
            ps.setString(1, role.name());
            ps.setInt(2, active ? 1 : 0);
            ps.setInt(3, userId);
            ps.executeUpdate();
        }
    }

    public void touchLastLogin(int userId) throws SQLException {
        try (Connection c = db.getConnection();
                PreparedStatement ps = c.prepareStatement("UPDATE usuario SET ultimo_acceso = ? WHERE id = ?")) {
            ps.setString(1, AppDatabase.now());
            ps.setInt(2, userId);
            ps.executeUpdate();
        }
    }

    public int countActiveAdmins() throws SQLException {
        try (Connection c = db.getConnection();
                PreparedStatement ps = c.prepareStatement("SELECT COUNT(*) FROM usuario WHERE rol = 'ADMIN' AND activo = 1");
                ResultSet rs = ps.executeQuery()) {
            return rs.next() ? rs.getInt(1) : 0;
        }
    }
}
