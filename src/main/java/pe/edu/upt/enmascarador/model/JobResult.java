package pe.edu.upt.enmascarador.model;

import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Estado y resultado de un trabajo asíncrono de enmascaramiento (RF013). Se consulta periódicamente desde la
 * interfaz web para mostrar el porcentaje de avance.
 */
public class JobResult {

    /** Estado del trabajo de enmascaramiento a lo largo de su ejecución. */
    public enum State {
        EN_COLA("En cola"),
        EN_PROCESO("En proceso"),
        COMPLETADO("Completado"),
        ERROR("Error crítico");

        private final String label;

        State(String label) {
            this.label = label;
        }

        public String getLabel() {
            return label;
        }
    }

    private static final DateTimeFormatter TS = DateTimeFormatter.ofPattern("HH:mm:ss");

    private final String jobId = UUID.randomUUID().toString();
    private final String username;
    private final String sourceDescription;
    private final String destinationDescription;
    private volatile State state = State.EN_COLA;
    private volatile String currentTable = "";
    private volatile long rowsDone;
    private volatile long rowsTotal;
    private volatile String errorMessage;
    private volatile long startedAtMillis;
    private volatile long finishedAtMillis;
    private volatile Path outputFile;
    private volatile Integer executionId;
    private final Map<String, TableResult> tableResults = Collections.synchronizedMap(new LinkedHashMap<>());
    private final List<OrphanCheck> orphanChecks = Collections.synchronizedList(new ArrayList<>());
    private final List<String> logLines = Collections.synchronizedList(new ArrayList<>());

    public JobResult(String username, String sourceDescription, String destinationDescription) {
        this.username = username;
        this.sourceDescription = sourceDescription;
        this.destinationDescription = destinationDescription;
    }

    /** Agrega una línea al log visible del trabajo. Nunca debe contener valores sensibles ni la semilla. */
    public void log(String level, String message) {
        synchronized (logLines) {
            if (logLines.size() >= 2000) {
                logLines.remove(0);
            }
            logLines.add(LocalDateTime.now().format(TS) + " [" + level + "] " + message);
        }
    }

    public int getProgressPercent() {
        if (state == State.COMPLETADO) {
            return 100;
        }
        if (rowsTotal <= 0) {
            return 0;
        }
        return (int) Math.min(99, (rowsDone * 100) / rowsTotal);
    }

    public long getDurationMillis() {
        if (startedAtMillis == 0) {
            return 0;
        }
        long end = finishedAtMillis == 0 ? System.currentTimeMillis() : finishedAtMillis;
        return end - startedAtMillis;
    }

    /** Rendimiento alcanzado en registros por minuto (RNF001). */
    public long getRowsPerMinute() {
        long ms = getDurationMillis();
        return ms <= 0 ? 0 : (rowsDone * 60_000L) / ms;
    }

    public long getTotalOrphans() {
        long total = 0;
        synchronized (orphanChecks) {
            for (OrphanCheck c : orphanChecks) {
                total += c.orphans();
            }
        }
        return total;
    }

    public int getMaskedColumnCount() {
        int count = 0;
        synchronized (tableResults) {
            for (TableResult t : tableResults.values()) {
                count += t.getMaskedColumns().size();
            }
        }
        return count;
    }

    public boolean isFinished() {
        return state == State.COMPLETADO || state == State.ERROR;
    }

    public void addRows(long n) {
        rowsDone += n;
    }

    public String getJobId() {
        return jobId;
    }

    public String getUsername() {
        return username;
    }

    public String getSourceDescription() {
        return sourceDescription;
    }

    public String getDestinationDescription() {
        return destinationDescription;
    }

    public State getState() {
        return state;
    }

    public void setState(State state) {
        this.state = state;
    }

    public String getCurrentTable() {
        return currentTable;
    }

    public void setCurrentTable(String currentTable) {
        this.currentTable = currentTable;
    }

    public long getRowsDone() {
        return rowsDone;
    }

    public long getRowsTotal() {
        return rowsTotal;
    }

    public void setRowsTotal(long rowsTotal) {
        this.rowsTotal = rowsTotal;
    }

    public String getErrorMessage() {
        return errorMessage;
    }

    public void setErrorMessage(String errorMessage) {
        this.errorMessage = errorMessage;
    }

    public long getStartedAtMillis() {
        return startedAtMillis;
    }

    public void setStartedAtMillis(long startedAtMillis) {
        this.startedAtMillis = startedAtMillis;
    }

    public long getFinishedAtMillis() {
        return finishedAtMillis;
    }

    public void setFinishedAtMillis(long finishedAtMillis) {
        this.finishedAtMillis = finishedAtMillis;
    }

    public Path getOutputFile() {
        return outputFile;
    }

    public void setOutputFile(Path outputFile) {
        this.outputFile = outputFile;
    }

    public boolean isHasOutputFile() {
        return outputFile != null;
    }

    public Integer getExecutionId() {
        return executionId;
    }

    public void setExecutionId(Integer executionId) {
        this.executionId = executionId;
    }

    public Map<String, TableResult> getTableResults() {
        return tableResults;
    }

    public List<TableResult> getTableResultList() {
        synchronized (tableResults) {
            return new ArrayList<>(tableResults.values());
        }
    }

    public List<OrphanCheck> getOrphanChecks() {
        synchronized (orphanChecks) {
            return new ArrayList<>(orphanChecks);
        }
    }

    public void addOrphanCheck(OrphanCheck check) {
        orphanChecks.add(check);
    }

    public List<String> getLogLines() {
        synchronized (logLines) {
            return new ArrayList<>(logLines);
        }
    }
}
