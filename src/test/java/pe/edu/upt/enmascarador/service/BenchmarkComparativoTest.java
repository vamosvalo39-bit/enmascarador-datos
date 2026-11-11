package pe.edu.upt.enmascarador.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import pe.edu.upt.enmascarador.dao.ConnectionManager;
import pe.edu.upt.enmascarador.dao.SourceDatabaseReaderDAO;
import pe.edu.upt.enmascarador.masking.TransformerFactory;
import pe.edu.upt.enmascarador.model.ConnectionProfile;
import pe.edu.upt.enmascarador.model.JobResult;
import pe.edu.upt.enmascarador.model.MaskingJobConfig;
import pe.edu.upt.enmascarador.model.Rule;
import pe.edu.upt.enmascarador.model.SchemaInfo;
import pe.edu.upt.enmascarador.model.Technique;

/**
 * Benchmark contra SQL Server Dynamic Data Masking y PostgreSQL Anonymizer (docs/benchmark).
 * Mide sobre la misma BD FinanTech las métricas que se midieron en esas herramientas y las imprime en consola.
 */
class BenchmarkComparativoTest {

    @TempDir
    static Path tmp;

    @Test
    void metricasDelBenchmark() throws Exception {
        Path demo = tmp.resolve("demo.db");
        DemoDatabaseBuilder.createSqlite(demo);
        ConnectionProfile source = ConnectionProfile.sqlite(ConnectionProfile.Kind.DEMO, demo, "demo.db");
        SchemaInspectorService inspector = new SchemaInspectorService();
        SchemaInfo schema;
        Map<String, Rule> rules;
        try (Connection c = ConnectionManager.openSource(source)) {
            schema = inspector.inspect(c, source.getEngine());
            rules = inspector.suggestRules(schema, new SourceDatabaseReaderDAO(c, source.getEngine()), null);
        }

        StringBuilder out = new StringBuilder("\n=== BENCHMARK: Enmascarador de Datos en BD (misma BD FinanTech) ===\n");

        // 1. Detección automática, sin escribir reglas
        var sensibles = rules.values().stream()
                .filter(r -> r.getTechnique() != Technique.COPY)
                .sorted((a, b) -> a.getKey().compareTo(b.getKey()))
                .toList();
        out.append("\n--- PASO 1. Detección automática: ").append(sensibles.size())
                .append(" columnas sensibles de ").append(rules.size()).append(" columnas ---\n");
        sensibles.forEach(r -> out.append(String.format("  %-28s %s%n", r.getKey(), r.getTechnique())));

        // 2 y 3. Pipeline completo dos veces con la misma semilla (determinismo)
        Path salida1 = tmp.resolve("salida1.db");
        Path salida2 = tmp.resolve("salida2.db");
        JobResult job = ejecutar(source, schema, rules, salida1);
        ejecutar(source, schema, rules, salida2);
        assertEquals(JobResult.State.COMPLETADO, job.getState(), job.getErrorMessage());

        try (Connection src = DriverManager.getConnection("jdbc:sqlite:" + demo);
                Connection dst = DriverManager.getConnection("jdbc:sqlite:" + salida1);
                Connection dst2 = DriverManager.getConnection("jdbc:sqlite:" + salida2)) {

            out.append("\n--- PASO 2. Enmascaramiento de toda la BD con FK y UNIQUE activas ---\n");
            out.append(String.format("  Estado: %s · %d filas · %d ms · %d filas/min%n", job.getState(),
                    job.getRowsDone(), job.getDurationMillis(), job.getRowsPerMinute()));
            out.append(String.format("  cuentas_total=%d  cuentas_huerfanas=%d  (verificación de %d FK: %d huérfanos)%n",
                    scalar(dst, "SELECT COUNT(*) FROM cuentas"),
                    scalar(dst, "SELECT COUNT(*) FROM cuentas c WHERE NOT EXISTS (SELECT 1 FROM clientes k WHERE k.dni = c.cliente_dni)"),
                    job.getOrphanChecks().size(), job.getTotalOrphans()));
            out.append(String.format("  clientes=%d  emails_distintos=%d  dni_distintos=%d%n",
                    scalar(dst, "SELECT COUNT(*) FROM clientes"),
                    scalar(dst, "SELECT COUNT(DISTINCT email) FROM clientes"),
                    scalar(dst, "SELECT COUNT(DISTINCT dni) FROM clientes")));

            out.append("\n--- PASO 3. Antes y después (5 primeros clientes) ---\n");
            Map<Long, String> antes = filas(src, "SELECT id, dni || ' | ' || nombres || ' ' || apellidos || ' | ' || email FROM clientes WHERE id <= 5");
            Map<Long, String> despues = filas(dst, "SELECT id, dni || ' | ' || nombres || ' ' || apellidos || ' | ' || email"
                    + " || ' | ' || telefono FROM clientes WHERE id <= 5");
            antes.keySet().stream().sorted().forEach(id -> out.append(String.format("  %d  %-62s ->  %s%n", id, antes.get(id), despues.get(id))));

            out.append("\n--- PASO 4. Formato de las tarjetas: BIN y dígito Luhn ---\n");
            Map<Long, String> tarjAntes = filas(src, "SELECT id, numero_tarjeta FROM tarjetas");
            Map<Long, String> tarjDespues = filas(dst, "SELECT id, numero_tarjeta FROM tarjetas");
            long luhn = tarjDespues.values().stream().filter(FormatPreservingService::isValidLuhn).count();
            long bin = tarjAntes.keySet().stream().filter(id -> tarjAntes.get(id).substring(0, 6).equals(tarjDespues.get(id).substring(0, 6))).count();
            long longitud = tarjAntes.keySet().stream().filter(id -> tarjAntes.get(id).length() == tarjDespues.get(id).length()).count();
            long cambiadas = tarjAntes.keySet().stream().filter(id -> !tarjAntes.get(id).equals(tarjDespues.get(id))).count();
            out.append(String.format("  tarjetas=%d  luhn_valido_despues=%d  bin_conservado=%d  longitud_conservada=%d  numero_cambiado=%d%n",
                    tarjAntes.size(), luhn, bin, longitud, cambiadas));
            tarjAntes.keySet().stream().sorted().limit(3)
                    .forEach(id -> out.append(String.format("  %s -> %s%n", tarjAntes.get(id), tarjDespues.get(id))));

            out.append("\n--- PASO 5. Determinismo: dos ejecuciones con la misma semilla ---\n");
            Map<Long, String> dniRun1 = filas(dst, "SELECT id, dni FROM clientes");
            Map<Long, String> dniRun2 = filas(dst2, "SELECT id, dni FROM clientes");
            long iguales = dniRun1.keySet().stream().filter(id -> dniRun1.get(id).equals(dniRun2.get(id))).count();
            out.append(String.format("  DNI iguales entre ejecución 1 y 2: %d de %d%n", iguales, dniRun1.size()));
            out.append(String.format("  DNI de 8 dígitos: %d de %d%n",
                    dniRun1.values().stream().filter(d -> d.matches("\\d{8}")).count(), dniRun1.size()));

            System.out.println(out);
            Files.writeString(Path.of("target", "benchmark-enmascarador.txt"), out, StandardCharsets.UTF_8);

            assertEquals(0, job.getTotalOrphans());
            assertEquals(tarjAntes.size(), luhn);
            assertEquals(dniRun1.size(), iguales);
            assertTrue(sensibles.size() > 10);
        }
    }

    private static JobResult ejecutar(ConnectionProfile source, SchemaInfo schema, Map<String, Rule> rules, Path salida)
            throws Exception {
        MaskingJobConfig cfg = new MaskingJobConfig();
        cfg.setSource(source);
        cfg.setSchema(schema);
        cfg.setTables(new ArrayList<>(schema.getTables().keySet()));
        cfg.setRules(rules.entrySet().stream().collect(Collectors.toMap(Map.Entry::getKey, e -> {
            Rule r = e.getValue();
            return new Rule(r.getTable(), r.getColumn(), r.getTechnique(), r.getSource(), r.getReason());
        })));
        cfg.setUsername("benchmark");
        cfg.setDestination(ConnectionProfile.sqlite(ConnectionProfile.Kind.SQLITE_OUTPUT, salida, salida.getFileName().toString()));
        JobResult job = new JobResult("benchmark", source.describe(), cfg.getDestination().describe());
        new MaskingEngine(new TransformerFactory("semilla-benchmark")).executePipeline(cfg, job);
        return job;
    }

    private static long scalar(Connection c, String sql) throws SQLException {
        try (Statement st = c.createStatement(); ResultSet rs = st.executeQuery(sql)) {
            rs.next();
            return rs.getLong(1);
        }
    }

    private static Map<Long, String> filas(Connection c, String sql) throws SQLException {
        Map<Long, String> m = new HashMap<>();
        try (Statement st = c.createStatement(); ResultSet rs = st.executeQuery(sql)) {
            while (rs.next()) {
                m.put(rs.getLong(1), rs.getString(2));
            }
        }
        return m;
    }
}
