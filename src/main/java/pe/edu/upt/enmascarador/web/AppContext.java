package pe.edu.upt.enmascarador.web;

import java.nio.file.Files;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import pe.edu.upt.enmascarador.config.AppConfig;
import pe.edu.upt.enmascarador.dao.ApiTokenDAO;
import pe.edu.upt.enmascarador.dao.AppDatabase;
import pe.edu.upt.enmascarador.dao.AuditExecutionLogDAO;
import pe.edu.upt.enmascarador.dao.MaskingProfileDAO;
import pe.edu.upt.enmascarador.dao.UsageStatsDAO;
import pe.edu.upt.enmascarador.dao.UserAccountDAO;
import pe.edu.upt.enmascarador.masking.TransformerFactory;
import pe.edu.upt.enmascarador.model.RoleEnum;
import pe.edu.upt.enmascarador.service.DemoDatabaseBuilder;
import pe.edu.upt.enmascarador.service.JobManager;
import pe.edu.upt.enmascarador.service.MaskingEngine;
import pe.edu.upt.enmascarador.service.MaskingProfiles;
import pe.edu.upt.enmascarador.service.SchemaInspectorService;
import pe.edu.upt.enmascarador.service.UsageService;

/** Contenedor de los servicios de la aplicación (se crea una sola vez al desplegar). */
public final class AppContext {

    private static final Logger LOG = LogManager.getLogger(AppContext.class);
    private static volatile AppContext instance;

    private final AppConfig config;
    private final AppDatabase database;
    private final UserAccountDAO userDao;
    private final AuditExecutionLogDAO auditDao;
    private final MaskingProfileDAO profileDao;
    private final ApiTokenDAO apiTokenDao;
    private final UsageService usageService;
    private final SchemaInspectorService schemaInspector;
    private final MaskingEngine maskingEngine;
    private final JobManager jobManager;

    private AppContext() throws Exception {
        config = AppConfig.get();
        database = new AppDatabase(config.getAppDbUrl(), config.getAppDbUser(), config.getAppDbPassword());
        database.initSchema();
        userDao = new UserAccountDAO(database);
        auditDao = new AuditExecutionLogDAO(database);
        profileDao = new MaskingProfileDAO(database);
        apiTokenDao = new ApiTokenDAO(database);
        usageService = new UsageService(new UsageStatsDAO(database));
        profileDao.seed(MaskingProfiles.defaults());
        seedUsers();
        schemaInspector = new SchemaInspectorService();
        maskingEngine = new MaskingEngine(new TransformerFactory(config.getMasterSalt()));
        jobManager = new JobManager(maskingEngine, auditDao, config.getTempDir());
        jobManager.setOnHistoryChanged(usageService::invalidate);
        if (!Files.exists(config.getDemoDatabasePath())) {
            DemoDatabaseBuilder.createSqlite(config.getDemoDatabasePath());
            LOG.info("BD demo FinanTech creada en {}", config.getDemoDatabasePath());
        }
        LOG.info("Enmascarador iniciado. Datos en {}", config.getDataDir());
    }

    private void seedUsers() throws Exception {
        if (userDao.count() > 0) {
            return;
        }
        userDao.create("admin", "Administrador del sistema", config.getAdminPassword(), RoleEnum.ADMIN);
        if (config.isSeedDemoUsers()) {
            userDao.create("desarrollador", "Desarrollador de pruebas", "Dev#2026", RoleEnum.DEVELOPER);
            userDao.create("auditor", "Auditor de cumplimiento", "Audit#2026", RoleEnum.AUDITOR);
        }
        LOG.warn("Usuarios iniciales creados. Cambie las contraseñas por defecto desde «Mi cuenta».");
    }

    public static synchronized AppContext init() throws Exception {
        if (instance == null) {
            instance = new AppContext();
        }
        return instance;
    }

    public static AppContext get() {
        if (instance == null) {
            throw new IllegalStateException("La aplicación no se inicializó correctamente");
        }
        return instance;
    }

    public static synchronized void shutdown() {
        if (instance != null) {
            instance.jobManager.shutdown();
            instance.database.close();
            instance = null;
        }
    }

    public AppConfig getConfig() {
        return config;
    }

    public UserAccountDAO getUserDao() {
        return userDao;
    }

    public AuditExecutionLogDAO getAuditDao() {
        return auditDao;
    }

    public MaskingProfileDAO getProfileDao() {
        return profileDao;
    }

    public ApiTokenDAO getApiTokenDao() {
        return apiTokenDao;
    }

    public UsageService getUsageService() {
        return usageService;
    }

    public SchemaInspectorService getSchemaInspector() {
        return schemaInspector;
    }

    public MaskingEngine getMaskingEngine() {
        return maskingEngine;
    }

    public JobManager getJobManager() {
        return jobManager;
    }
}
