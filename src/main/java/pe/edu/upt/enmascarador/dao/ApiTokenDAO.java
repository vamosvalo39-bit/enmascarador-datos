package pe.edu.upt.enmascarador.dao;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import pe.edu.upt.enmascarador.model.ApiToken;

/**
 * Tokens de acceso personales para la API REST (extensión de VS Code, CLI y agentes).
 *
 * <p>El token tiene la forma {@code enm_} + 32 bytes aleatorios en Base64URL. Se muestra una sola vez al crearlo; en la
 * BD solo se guarda su SHA-256, así que una copia de la BD interna no permite usar los tokens.
 */
public class ApiTokenDAO {

    public static final String TOKEN_PREFIX = "enm_";
    private static final int MAX_TOKENS_PER_USER = 10;
    private static final SecureRandom RANDOM = new SecureRandom();

    private final AppDatabase db;

    public ApiTokenDAO(AppDatabase db) {
        this.db = db;
    }

    /**
     * Crea un token para el usuario y devuelve su valor en claro (la única vez que existe fuera del cliente).
     *
     * @throws IllegalStateException si el usuario ya tiene el máximo de tokens
     */
    public String create(String username, String name) throws SQLException {
        if (list(username).size() >= MAX_TOKENS_PER_USER) {
            throw new IllegalStateException("Ya tiene " + MAX_TOKENS_PER_USER + " tokens. Revoque alguno antes de crear otro.");
        }
        byte[] raw = new byte[32];
        RANDOM.nextBytes(raw);
        String token = TOKEN_PREFIX + Base64.getUrlEncoder().withoutPadding().encodeToString(raw);
        try (Connection c = db.getConnection();
                PreparedStatement ps = c.prepareStatement(
                        "INSERT INTO api_token (usuario, nombre, prefijo, token_hash, creado_en) VALUES (?, ?, ?, ?, ?)")) {
            ps.setString(1, username);
            ps.setString(2, name);
            ps.setString(3, token.substring(0, 10));
            ps.setString(4, sha256(token));
            ps.setString(5, AppDatabase.now());
            ps.executeUpdate();
            if (!c.getAutoCommit()) {
                c.commit();
            }
        }
        return token;
    }

    /** Devuelve el username dueño del token, o null si no existe. Actualiza la fecha de último uso. */
    public String authenticate(String token) throws SQLException {
        if (token == null || !token.startsWith(TOKEN_PREFIX) || token.length() > 100) {
            return null;
        }
        String hash = sha256(token);
        try (Connection c = db.getConnection()) {
            String username = null;
            try (PreparedStatement ps = c.prepareStatement("SELECT usuario FROM api_token WHERE token_hash = ?")) {
                ps.setString(1, hash);
                try (ResultSet rs = ps.executeQuery()) {
                    if (rs.next()) {
                        username = rs.getString(1);
                    }
                }
            }
            if (username != null) {
                try (PreparedStatement ps = c.prepareStatement("UPDATE api_token SET ultimo_uso = ? WHERE token_hash = ?")) {
                    ps.setString(1, AppDatabase.now());
                    ps.setString(2, hash);
                    ps.executeUpdate();
                }
                if (!c.getAutoCommit()) {
                    c.commit();
                }
            }
            return username;
        }
    }

    public List<ApiToken> list(String username) throws SQLException {
        List<ApiToken> out = new ArrayList<>();
        try (Connection c = db.getConnection();
                PreparedStatement ps = c.prepareStatement(
                        "SELECT id, usuario, nombre, prefijo, creado_en, ultimo_uso FROM api_token WHERE usuario = ? ORDER BY id")) {
            ps.setString(1, username);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    ApiToken t = new ApiToken();
                    t.setId(rs.getInt(1));
                    t.setUsername(rs.getString(2));
                    t.setName(rs.getString(3));
                    t.setPrefix(rs.getString(4));
                    t.setCreatedAt(rs.getString(5));
                    t.setLastUsedAt(rs.getString(6));
                    out.add(t);
                }
            }
        }
        return out;
    }

    /** Revoca un token del usuario. Devuelve false si no existía o era de otro usuario. */
    public boolean revoke(String username, int id) throws SQLException {
        try (Connection c = db.getConnection();
                PreparedStatement ps = c.prepareStatement("DELETE FROM api_token WHERE id = ? AND usuario = ?")) {
            ps.setInt(1, id);
            ps.setString(2, username);
            int n = ps.executeUpdate();
            if (!c.getAutoCommit()) {
                c.commit();
            }
            return n > 0;
        }
    }

    static String sha256(String value) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 no disponible", e);
        }
    }
}
