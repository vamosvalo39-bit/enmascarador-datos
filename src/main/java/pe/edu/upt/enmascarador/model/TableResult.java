package pe.edu.upt.enmascarador.model;

import java.util.LinkedHashMap;
import java.util.Map;

/** Resultado del procesamiento de una tabla. */
public class TableResult {

    private final String table;
    private long rows;
    private long millis;
    private String status = "PENDIENTE";
    private final Map<String, String> maskedColumns = new LinkedHashMap<>();

    public TableResult(String table) {
        this.table = table;
    }

    /** Columnas enmascaradas en formato "columna:TECNICA;columna:TECNICA" (para historial y CSV). */
    public String getColumnsSummary() {
        StringBuilder sb = new StringBuilder();
        maskedColumns.forEach((c, t) -> {
            if (sb.length() > 0) {
                sb.append("; ");
            }
            sb.append(c).append(':').append(t);
        });
        return sb.toString();
    }

    public String getTable() {
        return table;
    }

    public long getRows() {
        return rows;
    }

    public void setRows(long rows) {
        this.rows = rows;
    }

    public long getMillis() {
        return millis;
    }

    public void setMillis(long millis) {
        this.millis = millis;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public Map<String, String> getMaskedColumns() {
        return maskedColumns;
    }
}
