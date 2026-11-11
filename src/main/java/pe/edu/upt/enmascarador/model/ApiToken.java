package pe.edu.upt.enmascarador.model;

/** Token de acceso personal para la API REST. El valor en claro nunca se guarda: solo su hash SHA-256. */
public class ApiToken {

    private int id;
    private String username;
    private String name;
    private String prefix;
    private String createdAt;
    private String lastUsedAt;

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

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    /** Primeros caracteres del token (p. ej. {@code enm_a1b2c3}) para reconocerlo sin revelarlo. */
    public String getPrefix() {
        return prefix;
    }

    public void setPrefix(String prefix) {
        this.prefix = prefix;
    }

    public String getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(String createdAt) {
        this.createdAt = createdAt;
    }

    public String getLastUsedAt() {
        return lastUsedAt;
    }

    public void setLastUsedAt(String lastUsedAt) {
        this.lastUsedAt = lastUsedAt;
    }
}
