package pe.edu.upt.enmascarador.model;

/** Detalle por tabla de una ejecución (tabla ejecucion_detalle). */
public class ExecutionDetail {

    private String table;
    private long rows;
    private String columns;
    private String status;
    private long millis;

    public ExecutionDetail() {
    }

    public ExecutionDetail(String table, long rows, String columns, String status, long millis) {
        this.table = table;
        this.rows = rows;
        this.columns = columns;
        this.status = status;
        this.millis = millis;
    }

    public String getTable() {
        return table;
    }

    public void setTable(String table) {
        this.table = table;
    }

    public long getRows() {
        return rows;
    }

    public void setRows(long rows) {
        this.rows = rows;
    }

    public String getColumns() {
        return columns;
    }

    public void setColumns(String columns) {
        this.columns = columns;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public long getMillis() {
        return millis;
    }

    public void setMillis(long millis) {
        this.millis = millis;
    }
}
