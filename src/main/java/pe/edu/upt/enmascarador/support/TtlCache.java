package pe.edu.upt.enmascarador.support;

import java.time.Duration;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.LongAdder;

/**
 * Caché en memoria con tiempo de vida (TTL) y tamaño máximo. Registra aciertos y fallos para la telemetría.
 * Se usa para resultados costosos que cambian poco: estadísticas del dashboard y metadatos de esquemas.
 *
 * @param <K> tipo de la clave
 * @param <V> tipo del valor
 */
public class TtlCache<K, V> {

    /** Carga un valor cuando no está en caché o expiró. */
    @FunctionalInterface
    public interface Loader<V, E extends Exception> {
        V load() throws E;
    }

    private record Entry<V>(V value, long expiresAt) {
    }

    private final String name;
    private final long ttlMillis;
    private final int maxEntries;
    private final Map<K, Entry<V>> entries = new ConcurrentHashMap<>();
    private final LongAdder hits = new LongAdder();
    private final LongAdder misses = new LongAdder();

    public TtlCache(String name, Duration ttl, int maxEntries) {
        this.name = name;
        this.ttlMillis = ttl.toMillis();
        this.maxEntries = Math.max(1, maxEntries);
        TelemetryService.get().registerCache(this);
    }

    /** Devuelve el valor en caché o lo calcula con {@code loader} y lo guarda. */
    public <E extends Exception> V get(K key, Loader<V, E> loader) throws E {
        long now = System.currentTimeMillis();
        Entry<V> e = entries.get(key);
        if (e != null && e.expiresAt() > now) {
            hits.increment();
            return e.value();
        }
        misses.increment();
        V value = loader.load();
        if (entries.size() >= maxEntries) {
            evict(now);
        }
        entries.put(key, new Entry<>(value, now + ttlMillis));
        return value;
    }

    /** Elimina las entradas vencidas; si la caché sigue llena, la vacía. */
    private void evict(long now) {
        entries.entrySet().removeIf(en -> en.getValue().expiresAt() <= now);
        if (entries.size() >= maxEntries) {
            entries.clear();
        }
    }

    public void invalidate(K key) {
        entries.remove(key);
    }

    public void clear() {
        entries.clear();
    }

    public String getName() {
        return name;
    }

    public long getHits() {
        return hits.sum();
    }

    public long getMisses() {
        return misses.sum();
    }

    public int getSize() {
        return entries.size();
    }

    public long getTtlSeconds() {
        return ttlMillis / 1000;
    }

    /** Porcentaje de aciertos (0 a 100); 0 si aún no hubo consultas. */
    public double getHitRate() {
        long total = getHits() + getMisses();
        return total == 0 ? 0 : 100.0 * getHits() / total;
    }
}
