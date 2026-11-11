package pe.edu.upt.enmascarador.service;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import pe.edu.upt.enmascarador.dao.AuditExecutionLogDAO;
import pe.edu.upt.enmascarador.model.ConnectionProfile;
import pe.edu.upt.enmascarador.model.ExecutionDetail;
import pe.edu.upt.enmascarador.model.ExecutionRecord;
import pe.edu.upt.enmascarador.model.JobResult;
import pe.edu.upt.enmascarador.model.MaskingJobConfig;
import pe.edu.upt.enmascarador.model.TableResult;
import pe.edu.upt.enmascarador.support.TelemetryService;

/**
 * Orquesta la ejecución asíncrona de trabajos (ExecutorService), guarda el historial y elimina archivos efímeros.
 */
public class JobManager {

    private static final Logger LOG = LogManager.getLogger(JobManager.class);
    private static final DateTimeFormatter TS = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private static final long FILE_TTL_MILLIS = TimeUnit.HOURS.toMillis(2);

    private final MaskingEngine engine;
    private final AuditExecutionLogDAO auditDao;
    private final Path tempDir;
    private final ExecutorService workers = Executors.newFixedThreadPool(2, r -> {
        Thread t = new Thread(r, "masking-job");
        t.setDaemon(true);
        return t;
    });
    private final ScheduledExecutorService janitor = Executors.newSingleThreadScheduledExecutor(r -> {
        Thread t = new Thread(r, "masking-cleanup");
        t.setDaemon(true);
        return t;
    });
    private final Map<String, JobResult> jobs = new ConcurrentHashMap<>();

    public JobManager(MaskingEngine engine, AuditExecutionLogDAO auditDao, Path tempDir) {
        this.engine = engine;
        this.auditDao = auditDao;
        this.tempDir = tempDir;
        janitor.scheduleAtFixedRate(this::cleanup, 10, 10, TimeUnit.MINUTES);
    }

    /** Se ejecuta cada vez que se guarda una ejecución en el historial (p. ej. para invalidar cachés de estadísticas). */
    private volatile Runnable onHistoryChanged = () -> { };

    public void setOnHistoryChanged(Runnable listener) {
        this.onHistoryChanged = listener == null ? () -> { } : listener;
    }

    /** Encola el trabajo y devuelve inmediatamente su identificador (jobId). */
    public JobResult submit(MaskingJobConfig cfg) {
        JobResult job = new JobResult(cfg.getUsername(), cfg.getSource().describe(), cfg.getDestination().describe());
        if (cfg.getDestination().getKind() == ConnectionProfile.Kind.SQLITE_OUTPUT) {
            job.setOutputFile(cfg.getDestination().getSqliteFile());
        }
        jobs.put(job.getJobId(), job);
        workers.submit(() -> run(cfg, job));
        return job;
    }

    /**
     * Ejecuta el trabajo en el hilo actual y espera su fin (API REST e integraciones). Sigue el mismo flujo que
     * {@link #submit}: borra el archivo subido (RN06), guarda el historial y registra la telemetría.
     */
    public JobResult runNow(MaskingJobConfig cfg) {
        JobResult job = new JobResult(cfg.getUsername(), cfg.getSource().describe(), cfg.getDestination().describe());
        if (cfg.getDestination().getKind() == ConnectionProfile.Kind.SQLITE_OUTPUT) {
            job.setOutputFile(cfg.getDestination().getSqliteFile());
        }
        jobs.put(job.getJobId(), job);
        run(cfg, job);
        return job;
    }

    private void run(MaskingJobConfig cfg, JobResult job) {
        try {
            engine.executePipeline(cfg, job);
        } finally {
            if (cfg.getSource().getKind() == ConnectionProfile.Kind.UPLOAD) {
                deleteQuietly(cfg.getSource().getSqliteFile());
                job.log("INFO", "Archivo SQLite subido eliminado del servidor (RN06).");
            }
            if (job.getState() == JobResult.State.ERROR && job.getOutputFile() != null) {
                deleteQuietly(job.getOutputFile());
                job.setOutputFile(null);
            }
            saveHistory(cfg, job);
            TelemetryService.get().recordJob(job.getState() == JobResult.State.COMPLETADO, job.getRowsDone());
        }
    }

    private void saveHistory(MaskingJobConfig cfg, JobResult job) {
        try {
            ExecutionRecord r = new ExecutionRecord();
            r.setUsername(job.getUsername());
            r.setMode("EJECUCION");
            r.setStatus(job.getState().name());
            r.setSourceEngine(cfg.getSource().getEngine().name());
            r.setSource(job.getSourceDescription());
            r.setDestinationEngine(cfg.getDestination().getEngine().name());
            r.setDestination(job.getDestinationDescription());
            r.setProfile(cfg.getProfileName());
            r.setTables(cfg.getTables().size());
            r.setRows(job.getRowsDone());
            r.setMaskedColumns(job.getMaskedColumnCount());
            r.setOrphans(job.getTotalOrphans());
            r.setDurationMillis(job.getDurationMillis());
            r.setRowsPerMinute(job.getRowsPerMinute());
            r.setStartedAt(format(job.getStartedAtMillis()));
            r.setFinishedAt(format(job.getFinishedAtMillis()));
            r.setMessage(job.getErrorMessage());
            for (TableResult tr : job.getTableResultList()) {
                r.getDetails().add(new ExecutionDetail(tr.getTable(), tr.getRows(), tr.getColumnsSummary(), tr.getStatus(), tr.getMillis()));
            }
            r.setLogLines(job.getLogLines());
            job.setExecutionId(auditDao.insert(r));
            onHistoryChanged.run();
        } catch (Exception e) {
            LOG.error("No se pudo guardar el historial del job {}", job.getJobId(), e);
        }
    }

    /** Registra en el historial una simulación Dry Run. */
    public void recordDryRun(MaskingJobConfig cfg, int tables, long sampledRows, int maskedColumns, long millis, String error) {
        TelemetryService.get().recordDryRun();
        try {
            ExecutionRecord r = new ExecutionRecord();
            r.setUsername(cfg.getUsername());
            r.setMode("DRY_RUN");
            r.setStatus(error == null ? "COMPLETADO" : "ERROR");
            r.setSourceEngine(cfg.getSource().getEngine().name());
            r.setSource(cfg.getSource().describe());
            r.setDestination("(ninguno: simulación)");
            r.setProfile(cfg.getProfileName());
            r.setTables(tables);
            r.setRows(sampledRows);
            r.setMaskedColumns(maskedColumns);
            r.setDurationMillis(millis);
            long now = System.currentTimeMillis();
            r.setStartedAt(format(now - millis));
            r.setFinishedAt(format(now));
            r.setMessage(error);
            auditDao.insert(r);
            onHistoryChanged.run();
        } catch (Exception e) {
            LOG.error("No se pudo guardar el historial del Dry Run", e);
        }
    }

    public JobResult get(String jobId) {
        return jobId == null ? null : jobs.get(jobId);
    }

    private static String format(long millis) {
        if (millis <= 0) {
            return null;
        }
        return LocalDateTime.ofInstant(Instant.ofEpochMilli(millis), ZoneId.systemDefault()).format(TS);
    }

    /** Borra trabajos y archivos temporales (subidas y BD generadas) con más de 2 horas de antigüedad. */
    void cleanup() {
        long limit = System.currentTimeMillis() - FILE_TTL_MILLIS;
        jobs.values().removeIf(j -> j.isFinished() && j.getFinishedAtMillis() < limit);
        try (Stream<Path> files = Files.walk(tempDir)) {
            files.filter(Files::isRegularFile).forEach(f -> {
                try {
                    if (Files.getLastModifiedTime(f).toMillis() < limit) {
                        Files.deleteIfExists(f);
                    }
                } catch (IOException ignored) {
                    // se reintenta en la próxima pasada
                }
            });
        } catch (IOException e) {
            LOG.warn("Limpieza de temporales incompleta: {}", e.getMessage());
        }
    }

    public static void deleteQuietly(Path file) {
        if (file == null) {
            return;
        }
        try {
            Files.deleteIfExists(file);
            Files.deleteIfExists(Path.of(file + "-wal"));
            Files.deleteIfExists(Path.of(file + "-shm"));
        } catch (IOException e) {
            LOG.warn("No se pudo eliminar {}: {}", file.getFileName(), e.getMessage());
        }
    }

    public void shutdown() {
        workers.shutdownNow();
        janitor.shutdownNow();
    }
}
