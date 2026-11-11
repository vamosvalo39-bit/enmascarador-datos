package pe.edu.upt.enmascarador.support;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

/** Caché con TTL y telemetría en memoria (requisitos no funcionales: caché y telemetría). */
class TtlCacheAndTelemetryTest {

    @Test
    void cacheGuardaElValorYCuentaAciertosYFallos() {
        TtlCache<String, Integer> cache = new TtlCache<>("prueba-ttl", Duration.ofMinutes(1), 10);
        AtomicInteger loads = new AtomicInteger();
        assertEquals(1, cache.get("a", loads::incrementAndGet));
        assertEquals(1, cache.get("a", loads::incrementAndGet));
        assertEquals(1, cache.get("a", loads::incrementAndGet));
        assertEquals(1, loads.get(), "solo la primera consulta llama al cargador");
        assertEquals(2, cache.getHits());
        assertEquals(1, cache.getMisses());
        assertEquals(66.67, cache.getHitRate(), 0.01);
    }

    @Test
    void cacheExpiraYRespetaElTamanoMaximo() throws Exception {
        TtlCache<Integer, Integer> cache = new TtlCache<>("prueba-expira", Duration.ofMillis(30), 3);
        AtomicInteger loads = new AtomicInteger();
        cache.get(1, loads::incrementAndGet);
        Thread.sleep(60);
        cache.get(1, loads::incrementAndGet);
        assertEquals(2, loads.get(), "el valor vencido se vuelve a cargar");
        for (int i = 0; i < 10; i++) {
            cache.get(100 + i, () -> 0);
        }
        assertTrue(cache.getSize() <= 3);
        cache.invalidate(109);
        cache.clear();
        assertEquals(0, cache.getSize());
    }

    @Test
    void telemetriaRegistraPeticionesLatenciaYCaches() {
        TelemetryService t = TelemetryService.get();
        long before = (long) t.snapshot().get("httpRequests");
        long api = (long) t.snapshot().get("apiRequests");
        for (int i = 1; i <= 100; i++) {
            t.recordHttp(i % 2 == 0, i == 100 ? 500 : 200, i * 1_000_000L);
        }
        new TtlCache<String, String>("prueba-telemetria", Duration.ofMinutes(1), 1).get("k", () -> "v");
        Map<String, Object> s = t.snapshot();
        assertEquals(before + 100, (long) s.get("httpRequests"));
        assertEquals(api + 50, (long) s.get("apiRequests"));
        assertTrue((long) s.get("http5xx") >= 1);
        assertTrue(t.latencyPercentileMillis(95) >= t.latencyAverageMillis());
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> caches = (List<Map<String, Object>>) s.get("caches");
        assertTrue(caches.stream().anyMatch(c -> "prueba-telemetria".equals(c.get("name")) && (long) c.get("misses") == 1));

        String prom = t.prometheus();
        assertTrue(prom.contains("# TYPE enmascarador_http_requests_total counter"));
        assertTrue(prom.contains("enmascarador_http_responses_total{class=\"5xx\"}"));
        assertTrue(prom.contains("enmascarador_rows_masked_total"));
    }

    @Test
    void telemetriaCuentaTrabajosYSesiones() {
        TelemetryService t = TelemetryService.get();
        long rows = (long) t.snapshot().get("rowsMasked");
        long failed = (long) t.snapshot().get("loginsFailed");
        t.recordJob(true, 1234);
        t.recordJob(false, 99);
        t.recordLogin(false);
        assertEquals(rows + 1234, (long) t.snapshot().get("rowsMasked"), "los trabajos fallidos no suman filas");
        assertEquals(failed + 1, (long) t.snapshot().get("loginsFailed"));
    }
}
