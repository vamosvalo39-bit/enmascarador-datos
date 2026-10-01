package pe.edu.upt.enmascarador.model;

import java.util.ArrayList;
import java.util.List;

/** Registro histórico de una ejecución (tabla ejecucion de la BD interna). Solo contiene metadatos, nunca datos. */
public class ExecutionRecord {

    private int id;
    private String username;
    private String mode;
    private String status;
    private String sourceEngine;
    private String source;
    private String destinationEngine;
    private String destination;
    private String profile;
    private int tables;
    private long rows;
    private int maskedColumns;
    private long orphans;
    private long durationMillis;
    private long rowsPerMinute;
    private String startedAt;
    private String finishedAt;
    private String message;
    private List<ExecutionDetail> details = new ArrayList<>();
    private List<String> logLines = new ArrayList<>();

    public boolean isDryRun() {
        return "DRY_RUN".equals(mode);
    }

    public String getModeLabel() {
        return isDryRun() ? "Dry Run" : "Ejecución definitiva";
    }

    public int getId() {
        return id;
    }

    public void setId(int id) {
        this.id = id;
    }

    public String getUsername() {
        return username;
    }

    public void setUsername(String username) {
        this.username = username;
    }

    public String getMode() {
        return mode;
    }

    public void setMode(String mode) {
        this.mode = mode;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public String getSourceEngine() {
        return sourceEngine;
    }

    public void setSourceEngine(String sourceEngine) {
        this.sourceEngine = sourceEngine;
    }

    public String getSource() {
        return source;
    }

    public void setSource(String source) {
        this.source = source;
    }

    public String getDestinationEngine() {
        return destinationEngine;
    }

    public void setDestinationEngine(String destinationEngine) {
        this.destinationEngine = destinationEngine;
    }

    public String getDestination() {
        return destination;
    }

    public void setDestination(String destination) {
        this.destination = destination;
    }

    public String getProfile() {
        return profile;
    }

    public void setProfile(String profile) {
        this.profile = profile;
    }

    public int getTables() {
        return tables;
    }

    public void setTables(int tables) {
        this.tables = tables;
    }

    public long getRows() {
        return rows;
    }

    public void setRows(long rows) {
        this.rows = rows;
    }

    public int getMaskedColumns() {
        return maskedColumns;
    }

    public void setMaskedColumns(int maskedColumns) {
        this.maskedColumns = maskedColumns;
    }

    public long getOrphans() {
        return orphans;
    }

    public void setOrphans(long orphans) {
        this.orphans = orphans;
    }

    public long getDurationMillis() {
        return durationMillis;
    }

    public void setDurationMillis(long durationMillis) {
        this.durationMillis = durationMillis;
    }

    public long getRowsPerMinute() {
        return rowsPerMinute;
    }

    public void setRowsPerMinute(long rowsPerMinute) {
        this.rowsPerMinute = rowsPerMinute;
    }

    public String getStartedAt() {
        return startedAt;
    }

    public void setStartedAt(String startedAt) {
        this.startedAt = startedAt;
    }

    public String getFinishedAt() {
        return finishedAt;
    }

    public void setFinishedAt(String finishedAt) {
        this.finishedAt = finishedAt;
    }

    public String getMessage() {
        return message;
    }

    public void setMessage(String message) {
        this.message = message;
    }

    public List<ExecutionDetail> getDetails() {
        return details;
    }

    public void setDetails(List<ExecutionDetail> details) {
        this.details = details;
    }

    public List<String> getLogLines() {
        return logLines;
    }

    public void setLogLines(List<String> logLines) {
        this.logLines = logLines;
    }
}
