package pe.edu.upt.enmascarador.model;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Estadísticas de utilización del producto en un periodo (dashboard de utilización y API {@code /api/v1/uso}).
 * Las filas son mapas con claves estables para que las vistas JSP, el JSON y la extensión de VS Code lean lo mismo.
 */
public class UsageStats {

    private int days;
    private String from;
    private String generatedAt;
    private final Map<String, Object> kpis = new LinkedHashMap<>();
    private final List<Map<String, Object>> byDay = new ArrayList<>();
    private final List<Map<String, Object>> byEngine = new ArrayList<>();
    private final List<Map<String, Object>> byTechnique = new ArrayList<>();
    private final List<Map<String, Object>> byProfile = new ArrayList<>();
    private final List<Map<String, Object>> byUser = new ArrayList<>();
    private final List<Map<String, Object>> topTables = new ArrayList<>();

    public int getDays() {
        return days;
    }

    public void setDays(int days) {
        this.days = days;
    }

    public String getFrom() {
        return from;
    }

    public void setFrom(String from) {
        this.from = from;
    }

    public String getGeneratedAt() {
        return generatedAt;
    }

    public void setGeneratedAt(String generatedAt) {
        this.generatedAt = generatedAt;
    }

    /** Indicadores: ejecuciones, dryRuns, definitivas, errores, filasEnmascaradas, huerfanos, filasPorMinuto, usuariosActivos, tasaExito. */
    public Map<String, Object> getKpis() {
        return kpis;
    }

    /** Una fila por día del periodo (incluye días sin uso): fecha, dryRuns, definitivas, errores, filas. */
    public List<Map<String, Object>> getByDay() {
        return byDay;
    }

    /** Ejecuciones por motor de origen: nombre, ejecuciones. */
    public List<Map<String, Object>> getByEngine() {
        return byEngine;
    }

    /** Columnas enmascaradas por familia de técnica: nombre, columnas. */
    public List<Map<String, Object>> getByTechnique() {
        return byTechnique;
    }

    /** Ejecuciones por perfil de enmascaramiento: nombre, ejecuciones. */
    public List<Map<String, Object>> getByProfile() {
        return byProfile;
    }

    /** Uso por usuario: username, rol, ejecuciones, filas, ultimaEjecucion, ultimoAcceso. */
    public List<Map<String, Object>> getByUser() {
        return byUser;
    }

    /** Tablas más enmascaradas: tabla, veces, filas. */
    public List<Map<String, Object>> getTopTables() {
        return topTables;
    }
}
