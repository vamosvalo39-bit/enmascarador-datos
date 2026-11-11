package pe.edu.upt.enmascarador.service;

import java.sql.SQLException;
import java.time.Duration;
import java.util.List;
import pe.edu.upt.enmascarador.dao.UsageStatsDAO;
import pe.edu.upt.enmascarador.model.UsageStats;
import pe.edu.upt.enmascarador.support.TtlCache;

/**
 * Estadísticas de utilización del producto con caché de 30 segundos: el dashboard y la API consultan el historial
 * sin repetir las agregaciones en cada recarga.
 */
public class UsageService {

    /** Periodos que ofrece el dashboard (días). */
    public static final List<Integer> PERIODS = List.of(7, 30, 90);
    public static final int DEFAULT_DAYS = 30;

    private final UsageStatsDAO dao;
    private final TtlCache<Integer, UsageStats> cache = new TtlCache<>("uso", Duration.ofSeconds(30), 8);

    public UsageService(UsageStatsDAO dao) {
        this.dao = dao;
    }

    /** Estadísticas de los últimos {@code days} días; los periodos fuera de {@link #PERIODS} usan el predeterminado. */
    public UsageStats stats(int days) throws SQLException {
        int d = PERIODS.contains(days) ? days : DEFAULT_DAYS;
        return cache.get(d, () -> dao.load(d));
    }

    /** Descarta las estadísticas en caché (se llama al terminar una ejecución). */
    public void invalidate() {
        cache.clear();
    }
}
