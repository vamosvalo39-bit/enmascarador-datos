package pe.edu.upt.enmascarador.model;

import com.password4j.Password;

/** Usuario de la aplicación. La contraseña se guarda solo como hash Argon2 (Password4j). */
public class User {

    private int id;
    private String username;
    private String fullName;
    private String passwordHash;
    private RoleEnum role;
    private boolean active;
    private String createdAt;
    private String lastLogin;

    public boolean verifyPassword(String rawPassword) {
        if (rawPassword == null || passwordHash == null) {
            return false;
        }
        try {
            return Password.check(rawPassword, passwordHash).withArgon2();
        } catch (RuntimeException e) {
            return false;
        }
    }

    public static String hashPassword(String rawPassword) {
        return Password.hash(rawPassword).addRandomSalt(16).withArgon2().getResult();
    }

    public int getId() {
        return id;
    }

    public void setId(int id) {
        this.id = id;
    }

    public String getUsername() {
        return username;
    }

    public void setUsername(String username) {
        this.username = username;
    }

    public String getFullName() {
        return fullName;
    }

    public void setFullName(String fullName) {
        this.fullName = fullName;
    }

    public String getPasswordHash() {
        return passwordHash;
    }

    public void setPasswordHash(String passwordHash) {
        this.passwordHash = passwordHash;
    }

    public RoleEnum getRole() {
        return role;
    }

    public void setRole(RoleEnum role) {
        this.role = role;
    }

    public boolean isActive() {
        return active;
    }

    public void setActive(boolean active) {
        this.active = active;
    }

    public String getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(String createdAt) {
        this.createdAt = createdAt;
    }

    public String getLastLogin() {
        return lastLogin;
    }

    public void setLastLogin(String lastLogin) {
        this.lastLogin = lastLogin;
    }

    public boolean isAdmin() {
        return role == RoleEnum.ADMIN;
    }

    public boolean hasRole(RoleEnum... roles) {
        for (RoleEnum r : roles) {
            if (r == role) {
                return true;
            }
        }
        return false;
    }
}
