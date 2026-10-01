package pe.edu.upt.enmascarador.service;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import pe.edu.upt.enmascarador.dao.ConnectionManager;
import pe.edu.upt.enmascarador.dao.DestinationDatabaseWriterDAO;
import pe.edu.upt.enmascarador.dao.SourceDatabaseReaderDAO;
import pe.edu.upt.enmascarador.masking.ITransformer;
import pe.edu.upt.enmascarador.masking.TransformerFactory;
import pe.edu.upt.enmascarador.model.ColumnInfo;
import pe.edu.upt.enmascarador.model.DataRow;
import pe.edu.upt.enmascarador.model.ForeignKeyInfo;
import pe.edu.upt.enmascarador.model.JobResult;
import pe.edu.upt.enmascarador.model.MaskingJobConfig;
import pe.edu.upt.enmascarador.model.OrphanCheck;
import pe.edu.upt.enmascarador.model.RowPreview;
import pe.edu.upt.enmascarador.model.SchemaInfo;
import pe.edu.upt.enmascarador.model.TableInfo;
import pe.edu.upt.enmascarador.model.TableResult;
import pe.edu.upt.enmascarador.model.Technique;

/**
 * Motor de enmascaramiento: pipeline ETL (extracción del origen en solo lectura, transformación en memoria y
 * carga por lotes en el destino) y simulación Dry Run.
 */
public class MaskingEngine {

    private static final Logger LOG = LogManager.getLogger(MaskingEngine.class);

    private final TransformerFactory transformerFactory;

    public MaskingEngine(TransformerFactory transformerFactory) {
        this.transformerFactory = transformerFactory;
    }

    // ================================================================ pipeline

    /** Ejecución definitiva (RF013). Se invoca desde un hilo del {@link JobManager}. */
    public void executePipeline(MaskingJobConfig cfg, JobResult job) {
        job.setState(JobResult.State.EN_PROCESO);
        job.setStartedAtMillis(System.currentTimeMillis());
        job.log("INFO", "Inicio del enmascaramiento. Origen: " + job.getSourceDescription());
        job.log("INFO", "Destino: " + job.getDestinationDescription());
        Connection src = null;
        Connection dst = null;
        DestinationDatabaseWriterDAO writer = null;
        try {
            src = ConnectionManager.openSource(cfg.getSource());
            dst = ConnectionManager.openDestination(cfg.getDestination());
            job.log("INFO", "BD origen abierta en modo solo lectura (RN01).");
            SchemaInfo schema = cfg.getSchema();
            SourceDatabaseReaderDAO reader = new SourceDatabaseReaderDAO(src, cfg.getSource().getEngine());
            writer = new DestinationDatabaseWriterDAO(dst, cfg.getDestination().getEngine());

            List<String> order = SchemaInspectorService.topologicalOrder(schema, cfg.getTables());
            job.log("INFO", "Orden de carga según dependencias de FK: " + String.join(" → ", order));

            long total = 0;
            for (String t : order) {
                total += reader.countRows(t);
            }
            job.setRowsTotal(total);
            job.log("INFO", "Registros a procesar: " + total);

            prepareDestination(cfg, schema, order, writer, job);
            writer.setForeignKeyChecks(false);
            for (String t : order) {
                processTable(cfg, schema.getTable(t), reader, writer, job);
            }
            writer.setForeignKeyChecks(true);

            verifyReferentialIntegrity(schema, order, writer, job);
            job.setState(JobResult.State.COMPLETADO);
            job.log("INFO", String.format(Locale.ROOT, "Proceso completado: %d registros en %.1f s (%d registros/min).",
                    job.getRowsDone(), job.getDurationMillis() / 1000.0, job.getRowsPerMinute()));
        } catch (Exception e) {
            if (writer != null) {
                writer.rollbackQuietly();
            }
            job.setState(JobResult.State.ERROR);
            job.setErrorMessage(rootMessage(e));
            job.log("ERROR", "Error crítico: " + rootMessage(e) + ". Se revirtió la transacción en curso.");
            LOG.error("Job {} falló", job.getJobId(), e);
        } finally {
            ConnectionManager.closeQuietly(src);
            ConnectionManager.closeQuietly(dst);
            job.setFinishedAtMillis(System.currentTimeMillis());
            job.setCurrentTable("");
        }
    }

    private void prepareDestination(MaskingJobConfig cfg, SchemaInfo schema, List<String> order,
            DestinationDatabaseWriterDAO writer, JobResult job) throws SQLException {
        Set<String> ready = new HashSet<>();
        for (String t : order) {
            if (writer.tableExists(t)) {
                ready.add(t.toLowerCase(Locale.ROOT));
                continue;
            }
            if (!cfg.isCreateTables()) {
                throw new SQLException("La tabla " + t + " no existe en la BD destino y la opción de crear tablas está desactivada");
            }
            writer.createTable(schema.getTable(t), ready);
            ready.add(t.toLowerCase(Locale.ROOT));
            job.log("INFO", "Tabla creada en destino: " + t);
        }
        if (cfg.isTruncateTables()) {
            writer.truncate(order);
            job.log("INFO", "Tablas destino vaciadas antes de la carga.");
        }
    }

    private void processTable(MaskingJobConfig cfg, TableInfo table, SourceDatabaseReaderDAO reader,
            DestinationDatabaseWriterDAO writer, JobResult job) throws SQLException {
        long start = System.currentTimeMillis();
        String name = table.getName();
        job.setCurrentTable(name);
        TableResult tr = new TableResult(name);
        tr.setStatus("EN PROCESO");
        job.getTableResults().put(name, tr);

        List<String> columns = new ArrayList<>();
        ITransformer[] transformers = new ITransformer[table.getColumns().size()];
        for (int i = 0; i < table.getColumns().size(); i++) {
            ColumnInfo c = table.getColumns().get(i);
            columns.add(c.getName());
            Technique tech = cfg.techniqueFor(name, c.getName());
            transformers[i] = transformerFactory.create(tech, c, () -> {
                try {
                    return reader.readColumnValues(name, c.getName());
                } catch (SQLException e) {
                    throw new IllegalStateException("No se pudieron leer los valores para la mezcla de " + c.getName(), e);
                }
            });
            if (tech.isMasking()) {
                tr.getMaskedColumns().put(c.getName(), tech.name());
            }
        }

        int batch = Math.max(1, cfg.getBatchSize());
        long[] count = {0};
        try (DestinationDatabaseWriterDAO.BatchInserter inserter = writer.inserter(name, columns)) {
            reader.streamRows(name, columns, batch, row -> {
                for (int i = 0; i < row.length; i++) {
                    row[i] = transformers[i].transform(row[i]);
                }
                inserter.add(row);
                count[0]++;
                if (count[0] % batch == 0) {
                    inserter.flush();
                    job.addRows(batch);
                }
            });
            int rest = inserter.flush();
            job.addRows(rest);
        }
        tr.setRows(count[0]);
        tr.setMillis(System.currentTimeMillis() - start);
        tr.setStatus("OK");
        job.log("INFO", "Tabla " + name + ": " + count[0] + " registros, " + tr.getMaskedColumns().size()
                + " columnas enmascaradas" + (tr.getMaskedColumns().isEmpty() ? "" : " (" + tr.getColumnsSummary() + ")") + ".");
    }

    private void verifyReferentialIntegrity(SchemaInfo schema, List<String> tables, DestinationDatabaseWriterDAO writer,
            JobResult job) throws SQLException {
        Set<String> included = new HashSet<>();
        tables.forEach(t -> included.add(t.toLowerCase(Locale.ROOT)));
        for (ForeignKeyInfo fk : schema.getAllForeignKeys()) {
            if (!included.contains(fk.table().toLowerCase(Locale.ROOT)) || !included.contains(fk.refTable().toLowerCase(Locale.ROOT))) {
                continue;
            }
            long orphans = writer.countOrphans(fk);
            job.addOrphanCheck(new OrphanCheck(fk.getLabel(), orphans));
            job.log(orphans == 0 ? "INFO" : "WARN", "Integridad referencial " + fk.getLabel() + ": " + orphans + " huérfanos.");
        }
    }

    // ================================================================ dry run

    /** Simulación sobre una muestra de hasta N registros por tabla, sin escribir en ninguna BD (RF012). */
    public List<RowPreview> executeDryRun(MaskingJobConfig cfg) throws SQLException {
        List<RowPreview> previews = new ArrayList<>();
        try (Connection src = ConnectionManager.openSource(cfg.getSource())) {
            SourceDatabaseReaderDAO reader = new SourceDatabaseReaderDAO(src, cfg.getSource().getEngine());
            SchemaInfo schema = cfg.getSchema();
            for (String t : SchemaInspectorService.topologicalOrder(schema, cfg.getTables())) {
                TableInfo table = schema.getTable(t);
                List<String> columns = new ArrayList<>();
                List<String> techniques = new ArrayList<>();
                ITransformer[] transformers = new ITransformer[table.getColumns().size()];
                RowPreview preview;
                List<String> notes = new ArrayList<>();
                for (int i = 0; i < table.getColumns().size(); i++) {
                    ColumnInfo c = table.getColumns().get(i);
                    columns.add(c.getName());
                    Technique tech = cfg.techniqueFor(t, c.getName());
                    if (tech == Technique.SHUFFLE) {
                        notes.add("RN07: la mezcla de «" + c.getName() + "» se omite en Dry Run (requiere todos los registros).");
                        transformers[i] = ITransformer.IDENTITY;
                    } else {
                        transformers[i] = transformerFactory.create(tech, c);
                    }
                    techniques.add(tech.name());
                }
                preview = new RowPreview(t, columns, techniques);
                preview.getNotes().addAll(notes);
                preview.setTotalRows(table.getRowCount());
                for (Object[] row : reader.sampleRows(t, columns, cfg.getDryRunLimit())) {
                    DataRow original = new DataRow(columns, row);
                    DataRow masked = applyTransformations(original, transformers);
                    preview.addRow(format(original), format(masked));
                }
                previews.add(preview);
            }
        }
        return previews;
    }

    /** Aplica a una fila las transformaciones de cada columna (devuelve una copia; la original no cambia). */
    DataRow applyTransformations(DataRow sourceRow, ITransformer[] transformers) {
        DataRow out = sourceRow.copy();
        for (int i = 0; i < out.size(); i++) {
            out.set(i, transformers[i].transform(out.get(i)));
        }
        return out;
    }

    private static List<String> format(DataRow row) {
        List<String> out = new ArrayList<>(row.size());
        for (Object v : row.getValues()) {
            out.add(display(v));
        }
        return out;
    }

    public static String display(Object v) {
        if (v == null) {
            return null;
        }
        if (v instanceof byte[] b) {
            return "[binario " + b.length + " bytes]";
        }
        if (v instanceof BigDecimal bd) {
            return bd.toPlainString();
        }
        if (v instanceof Double d && d == Math.rint(d) && !Double.isInfinite(d)) {
            return String.valueOf(d);
        }
        return v.toString();
    }

    static String rootMessage(Throwable e) {
        Throwable t = e;
        while (t.getCause() != null && t.getCause() != t) {
            t = t.getCause();
        }
        String msg = t.getMessage();
        return msg == null ? t.getClass().getSimpleName() : msg;
    }
}
