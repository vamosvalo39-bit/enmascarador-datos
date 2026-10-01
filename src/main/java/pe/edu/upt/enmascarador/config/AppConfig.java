package pe.edu.upt.enmascarador.config;

import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.security.SecureRandom;
import java.util.Base64;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/**
 * Configuración de la aplicación leída desde variables de entorno (o propiedades de sistema -D).
 *
 * <p>Variables soportadas:
 * <ul>
 *   <li>MASKING_MASTER_SALT: semilla secreta del enmascaramiento determinista (RN02). Nunca se guarda en BD ni logs.</li>
 *   <li>APP_DB_URL / APP_DB_USER / APP_DB_PASSWORD: BD interna (usuarios, perfiles, historial).</li>
 *   <li>DATABASE_URL: alternativa con formato de Railway (postgresql://usuario:clave@host:puerto/bd).</li>
 *   <li>DATA_DIR: carpeta de datos (BD interna SQLite, BD demo, logs).</li>
 *   <li>ADMIN_PASSWORD: contraseña inicial del usuario admin.</li>
 *   <li>SEED_DEMO_USERS: crea los usuarios de demostración desarrollador y auditor (true por defecto).</li>
 *   <li>MAX_UPLOAD_MB: tamaño máximo de archivos SQLite subidos (50 por defecto).</li>
 * </ul>
 */
public final class AppConfig {

    private static final Logger LOG = LogManager.getLogger(AppConfig.class);
    private static volatile AppConfig instance;

    private final String masterSalt;
    private final boolean saltFromEnvironment;
    private final String appDbUrl;
    private final String appDbUser;
    private final String appDbPassword;
    private final Path dataDir;
    private final Path tempDir;
    private final String adminPassword;
    private final boolean seedDemoUsers;
    private final long maxUploadBytes;

    private AppConfig() {
        this.dataDir = Paths.get(env("DATA_DIR", Paths.get(System.getProperty("user.home"), "enmascarador-data").toString()))
                .toAbsolutePath().normalize();
        this.tempDir = Paths.get(System.getProperty("java.io.tmpdir"), "enmascarador").toAbsolutePath().normalize();
        try {
            Files.createDirectories(dataDir);
            Files.createDirectories(tempDir);
        } catch (Exception e) {
            throw new IllegalStateException("No se pudo crear el directorio de datos: " + dataDir, e);
        }

        String salt = env("MASKING_MASTER_SALT", null);
        if (salt == null || salt.isBlank()) {
            byte[] random = new byte[32];
            new SecureRandom().nextBytes(random);
            salt = Base64.getEncoder().encodeToString(random);
            this.saltFromEnvironment = false;
            LOG.warn("MASKING_MASTER_SALT no está definida: se usa una semilla temporal aleatoria. "
                    + "Los resultados no serán reproducibles entre reinicios.");
        } else {
            this.saltFromEnvironment = true;
        }
        this.masterSalt = salt;

        String url = env("APP_DB_URL", null);
        String user = env("APP_DB_USER", null);
        String pass = env("APP_DB_PASSWORD", null);
        String railwayUrl = env("DATABASE_URL", null);
        if ((url == null || url.isBlank()) && railwayUrl != null && !railwayUrl.isBlank()) {
            String[] parsed = parseDatabaseUrl(railwayUrl);
            url = parsed[0];
            user = parsed[1];
            pass = parsed[2];
        }
        if (url == null || url.isBlank()) {
            url = "jdbc:sqlite:" + dataDir.resolve("enmascarador_app.db").toString().replace('\\', '/');
        }
        this.appDbUrl = url;
        this.appDbUser = user;
        this.appDbPassword = pass;

        this.adminPassword = env("ADMIN_PASSWORD", "Admin#2026");
        this.seedDemoUsers = Boolean.parseBoolean(env("SEED_DEMO_USERS", "true"));
        this.maxUploadBytes = Long.parseLong(env("MAX_UPLOAD_MB", "50")) * 1024L * 1024L;
    }

    public static AppConfig get() {
        if (instance == null) {
            synchronized (AppConfig.class) {
                if (instance == null) {
                    instance = new AppConfig();
                }
            }
        }
        return instance;
    }

    private static String env(String name, String def) {
        String v = System.getProperty(name);
        if (v == null || v.isBlank()) {
            v = System.getenv(name);
        }
        return (v == null || v.isBlank()) ? def : v.trim();
    }

    /** Convierte postgresql://user:pass@host:port/db (formato Railway/Heroku) a URL JDBC. */
    static String[] parseDatabaseUrl(String raw) {
        URI uri = URI.create(raw.replaceFirst("^postgres(ql)?://", "http://").replaceFirst("^mysql://", "http://"));
        String scheme = raw.startsWith("mysql") ? "mariadb" : "postgresql";
        String userInfo = uri.getRawUserInfo();
        String user = null;
        String pass = null;
        if (userInfo != null) {
            int idx = userInfo.indexOf(':');
            user = java.net.URLDecoder.decode(idx >= 0 ? userInfo.substring(0, idx) : userInfo, java.nio.charset.StandardCharsets.UTF_8);
            pass = idx >= 0 ? java.net.URLDecoder.decode(userInfo.substring(idx + 1), java.nio.charset.StandardCharsets.UTF_8) : null;
        }
        int port = uri.getPort() > 0 ? uri.getPort() : ("postgresql".equals(scheme) ? 5432 : 3306);
        String jdbc = "jdbc:" + scheme + "://" + uri.getHost() + ":" + port + uri.getPath();
        return new String[] {jdbc, user, pass};
    }

    /** Semilla maestra. Solo la usa {@code DeterministicHashService}; nunca debe imprimirse. */
    public String getMasterSalt() {
        return masterSalt;
    }

    public boolean isSaltFromEnvironment() {
        return saltFromEnvironment;
    }

    public String getAppDbUrl() {
        return appDbUrl;
    }

    public String getAppDbUser() {
        return appDbUser;
    }

    public String getAppDbPassword() {
        return appDbPassword;
    }

    public Path getDataDir() {
        return dataDir;
    }

    public Path getTempDir() {
        return tempDir;
    }

    public String getAdminPassword() {
        return adminPassword;
    }

    public boolean isDefaultAdminPassword() {
        return "Admin#2026".equals(adminPassword);
    }

    public boolean isSeedDemoUsers() {
        return seedDemoUsers;
    }

    public long getMaxUploadBytes() {
        return maxUploadBytes;
    }

    public Path getDemoDatabasePath() {
        return dataDir.resolve("finantech_demo.db");
    }
}
