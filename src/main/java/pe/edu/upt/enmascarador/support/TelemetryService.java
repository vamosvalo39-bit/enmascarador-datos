package pe.edu.upt.enmascarador.support;

import java.lang.management.ManagementFactory;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.LongAdder;

/**
 * Telemetría de la aplicación en memoria: peticiones HTTP y de la API, latencia, inicios de sesión, trabajos de
 * enmascaramiento, filas procesadas, uso de cachés y memoria de la JVM.
 *
 * <p>Se consulta en el dashboard de utilización y se expone en formato Prometheus en {@code /metrics}. No guarda
 * datos personales: solo contadores y tiempos.
 */
public final class TelemetryService {

    private static final TelemetryService INSTANCE = new TelemetryService();
    private static final int LATENCY_WINDOW = 2048;

    private final long startedAtMillis = System.currentTimeMillis();
    private final LongAdder httpRequests = new LongAdder();
    private final LongAdder[] httpByStatusClass = new LongAdder[6];
    private final LongAdder apiRequests = new LongAdder();
    private final LongAdder loginsOk = new LongAdder();
    private final LongAdder loginsFailed = new LongAdder();
    private final LongAdder jobsCompleted = new LongAdder();
    private final LongAdder jobsFailed = new LongAdder();
    private final LongAdder dryRuns = new LongAdder();
    private final LongAdder rowsMasked = new LongAdder();
    private final long[] latenciesMicros = new long[LATENCY_WINDOW];
    private int latencyPos;
    private int latencyCount;
    private final List<TtlCache<?, ?>> caches = new CopyOnWriteArrayList<>();

    private TelemetryService() {
        for (int i = 0; i < httpByStatusClass.length; i++) {
            httpByStatusClass[i] = new LongAdder();
        }
    }

    public static TelemetryService get() {
        return INSTANCE;
    }

    // ------------------------------------------------------------ registro

    /** Registra una petición HTTP atendida (estado y duración). */
    public void recordHttp(boolean api, int status, long nanos) {
        httpRequests.increment();
        if (api) {
            apiRequests.increment();
        }
        int cls = status / 100;
        httpByStatusClass[cls >= 1 && cls <= 5 ? cls : 0].increment();
        synchronized (latenciesMicros) {
            latenciesMicros[latencyPos] = nanos / 1000;
            latencyPos = (latencyPos + 1) % LATENCY_WINDOW;
            latencyCount = Math.min(latencyCount + 1, LATENCY_WINDOW);
        }
    }

    public void recordLogin(boolean ok) {
        (ok ? loginsOk : loginsFailed).increment();
    }

    public void recordJob(boolean ok, long rows) {
        (ok ? jobsCompleted : jobsFailed).increment();
        if (ok) {
            rowsMasked.add(rows);
        }
    }

    public void recordDryRun() {
        dryRuns.increment();
    }

    void registerCache(TtlCache<?, ?> cache) {
        caches.add(cache);
    }

    // ------------------------------------------------------------ lectura

    /** Percentil de latencia en milisegundos sobre las últimas peticiones (ventana deslizante). */
    double latencyPercentileMillis(double percentile) {
        long[] copy;
        synchronized (latenciesMicros) {
            copy = Arrays.copyOf(latenciesMicros, latencyCount);
        }
        if (copy.length == 0) {
            return 0;
        }
        Arrays.sort(copy);
        int idx = (int) Math.ceil(percentile / 100.0 * copy.length) - 1;
        return copy[Math.max(0, Math.min(idx, copy.length - 1))] / 1000.0;
    }

    double latencyAverageMillis() {
        synchronized (latenciesMicros) {
            if (latencyCount == 0) {
                return 0;
            }
            long sum = 0;
            for (int i = 0; i < latencyCount; i++) {
                sum += latenciesMicros[i];
            }
            return sum / 1000.0 / latencyCount;
        }
    }

    /** Fotografía de todas las métricas, con claves estables para el dashboard y la API. */
    public Map<String, Object> snapshot() {
        Runtime rt = Runtime.getRuntime();
        long used = rt.totalMemory() - rt.freeMemory();
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("uptimeSeconds", (System.currentTimeMillis() - startedAtMillis) / 1000);
        m.put("httpRequests", httpRequests.sum());
        m.put("http2xx", httpByStatusClass[2].sum());
        m.put("http3xx", httpByStatusClass[3].sum());
        m.put("http4xx", httpByStatusClass[4].sum());
        m.put("http5xx", httpByStatusClass[5].sum());
        m.put("apiRequests", apiRequests.sum());
        m.put("latencyAvgMs", round(latencyAverageMillis()));
        m.put("latencyP95Ms", round(latencyPercentileMillis(95)));
        m.put("loginsOk", loginsOk.sum());
        m.put("loginsFailed", loginsFailed.sum());
        m.put("jobsCompleted", jobsCompleted.sum());
        m.put("jobsFailed", jobsFailed.sum());
        m.put("dryRuns", dryRuns.sum());
        m.put("rowsMasked", rowsMasked.sum());
        m.put("heapUsedMb", used / (1024 * 1024));
        m.put("heapMaxMb", rt.maxMemory() / (1024 * 1024));
        m.put("threads", ManagementFactory.getThreadMXBean().getThreadCount());
        List<Map<String, Object>> cacheList = new ArrayList<>();
        for (TtlCache<?, ?> c : caches) {
            Map<String, Object> cm = new LinkedHashMap<>();
            cm.put("name", c.getName());
            cm.put("size", c.getSize());
            cm.put("hits", c.getHits());
            cm.put("misses", c.getMisses());
            cm.put("hitRate", round(c.getHitRate()));
            cm.put("ttlSeconds", c.getTtlSeconds());
            cacheList.add(cm);
        }
        m.put("caches", cacheList);
        return m;
    }

    /** Métricas en el formato de texto de Prometheus (para Grafana u otras herramientas de monitoreo). */
    public String prometheus() {
        Map<String, Object> s = snapshot();
        StringBuilder sb = new StringBuilder();
        gauge(sb, "enmascarador_uptime_seconds", "Segundos desde el inicio", s.get("uptimeSeconds"));
        counter(sb, "enmascarador_http_requests_total", "Peticiones HTTP atendidas", s.get("httpRequests"));
        sb.append("# HELP enmascarador_http_responses_total Respuestas HTTP por clase de estado\n")
                .append("# TYPE enmascarador_http_responses_total counter\n");
        for (int cls = 2; cls <= 5; cls++) {
            sb.append("enmascarador_http_responses_total{class=\"").append(cls).append("xx\"} ")
                    .append(s.get("http" + cls + "xx")).append('\n');
        }
        counter(sb, "enmascarador_api_requests_total", "Peticiones a la API REST", s.get("apiRequests"));
        gauge(sb, "enmascarador_http_latency_avg_ms", "Latencia media (ms, últimas peticiones)", s.get("latencyAvgMs"));
        gauge(sb, "enmascarador_http_latency_p95_ms", "Latencia percentil 95 (ms, últimas peticiones)", s.get("latencyP95Ms"));
        counter(sb, "enmascarador_logins_ok_total", "Inicios de sesión correctos", s.get("loginsOk"));
        counter(sb, "enmascarador_logins_failed_total", "Inicios de sesión fallidos", s.get("loginsFailed"));
        counter(sb, "enmascarador_jobs_completed_total", "Ejecuciones definitivas completadas", s.get("jobsCompleted"));
        counter(sb, "enmascarador_jobs_failed_total", "Ejecuciones definitivas con error", s.get("jobsFailed"));
        counter(sb, "enmascarador_dry_runs_total", "Simulaciones Dry Run", s.get("dryRuns"));
        counter(sb, "enmascarador_rows_masked_total", "Filas enmascaradas en ejecuciones definitivas", s.get("rowsMasked"));
        gauge(sb, "enmascarador_jvm_heap_used_mb", "Memoria heap usada (MB)", s.get("heapUsedMb"));
        gauge(sb, "enmascarador_jvm_threads", "Hilos de la JVM", s.get("threads"));
        sb.append("# HELP enmascarador_cache_hits_total Aciertos de caché\n# TYPE enmascarador_cache_hits_total counter\n");
        for (TtlCache<?, ?> c : caches) {
            sb.append("enmascarador_cache_hits_total{cache=\"").append(c.getName()).append("\"} ").append(c.getHits()).append('\n');
        }
        sb.append("# HELP enmascarador_cache_misses_total Fallos de caché\n# TYPE enmascarador_cache_misses_total counter\n");
        for (TtlCache<?, ?> c : caches) {
            sb.append("enmascarador_cache_misses_total{cache=\"").append(c.getName()).append("\"} ").append(c.getMisses()).append('\n');
        }
        return sb.toString();
    }

    private static void counter(StringBuilder sb, String name, String help, Object value) {
        sb.append("# HELP ").append(name).append(' ').append(help).append('\n')
                .append("# TYPE ").append(name).append(" counter\n").append(name).append(' ').append(value).append('\n');
    }

    private static void gauge(StringBuilder sb, String name, String help, Object value) {
        sb.append("# HELP ").append(name).append(' ').append(help).append('\n')
                .append("# TYPE ").append(name).append(" gauge\n").append(name).append(' ').append(value).append('\n');
    }

    private static double round(double v) {
        return Double.parseDouble(String.format(Locale.ROOT, "%.2f", v));
    }
}
