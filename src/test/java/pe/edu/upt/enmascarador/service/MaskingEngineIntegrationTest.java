package pe.edu.upt.enmascarador.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import pe.edu.upt.enmascarador.dao.ConnectionManager;
import pe.edu.upt.enmascarador.dao.SourceDatabaseReaderDAO;
import pe.edu.upt.enmascarador.masking.TransformerFactory;
import pe.edu.upt.enmascarador.model.ConnectionProfile;
import pe.edu.upt.enmascarador.model.JobResult;
import pe.edu.upt.enmascarador.model.MaskingJobConfig;
import pe.edu.upt.enmascarador.model.MaskingProfile;
import pe.edu.upt.enmascarador.model.RowPreview;
import pe.edu.upt.enmascarador.model.Rule;
import pe.edu.upt.enmascarador.model.SchemaInfo;
import pe.edu.upt.enmascarador.model.Technique;

/** Prueba de extremo a extremo sobre la BD demo FinanTech: SQLite origen → SQLite destino. */
class MaskingEngineIntegrationTest {

    @TempDir
    static Path tmp;

    static Path demo;
    static ConnectionProfile source;
    static SchemaInfo schema;
    static Map<String, Rule> rules;
    static final SchemaInspectorService INSPECTOR = new SchemaInspectorService();

    @BeforeAll
    static void setUp() throws Exception {
        demo = tmp.resolve("demo.db");
        DemoDatabaseBuilder.createSqlite(demo);
        source = ConnectionProfile.sqlite(ConnectionProfile.Kind.DEMO, demo, "demo.db");
        try (Connection c = ConnectionManager.openSource(source)) {
            schema = INSPECTOR.inspect(c, source.getEngine());
            rules = INSPECTOR.suggestRules(schema, new SourceDatabaseReaderDAO(c, source.getEngine()), null);
        }
    }

    private static Technique tech(String table, String column) {
        return rules.get(Rule.key(table, column)).getTechnique();
    }

    @Test
    void deteccionAutomaticaDeColumnasSensibles() {
        assertEquals(8, schema.getTables().size());
        assertEquals(Technique.COPY, tech("clientes", "id"), "RN03: claves sustitutas sin cambio");
        assertEquals(Technique.FPE_DNI, tech("clientes", "dni"));
        assertEquals(Technique.SUBST_FIRST_NAME, tech("clientes", "nombres"));
        assertEquals(Technique.SUBST_LAST_NAME, tech("clientes", "apellidos"));
        assertEquals(Technique.SUBST_EMAIL, tech("clientes", "email"));
        assertEquals(Technique.FPE_DIGITS, tech("clientes", "telefono"));
        assertEquals(Technique.SUBST_ADDRESS, tech("clientes", "direccion"));
        assertEquals(Technique.OBF_DATE, tech("clientes", "fecha_nacimiento"));
        assertEquals(Technique.COPY, tech("clientes", "fecha_registro"));
        assertEquals(Technique.FPE_DNI, tech("cuentas", "cliente_dni"), "FK por clave natural");
        assertEquals(Technique.FPE_DIGITS, tech("cuentas", "numero_cuenta"));
        assertEquals(Technique.SHUFFLE, tech("cuentas", "saldo"));
        assertEquals(Technique.FPE_CARD, tech("tarjetas", "numero_tarjeta"));
        assertEquals(Technique.COPY, tech("tarjetas", "cuenta_id"));
        assertEquals(Technique.SUBST_FULL_NAME, tech("empleados", "nombre_completo"));
        assertEquals(Technique.SUBST_TEXT, tech("atenciones", "diagnostico"));
        assertEquals(Technique.COPY, tech("transacciones", "descripcion"));
    }

    @Test
    void reglasDeNegocioSeValidan() {
        Map<String, Rule> copy = copyRules();
        assertTrue(INSPECTOR.validate(schema, copy).isValid());
        copy.get(Rule.key("clientes", "dni")).setTechnique(Technique.SHUFFLE);
        assertFalse(INSPECTOR.validate(schema, copy).isValid(), "RN04: mezcla en columna UNIQUE");

        Map<String, Rule> copy2 = copyRules();
        copy2.get(Rule.key("clientes", "id")).setTechnique(Technique.OBF_NUMBER);
        assertFalse(INSPECTOR.validate(schema, copy2).isValid(), "RN03: clave sustituta");

        Map<String, Rule> copy3 = copyRules();
        copy3.get(Rule.key("clientes", "dni")).setTechnique(Technique.FPE_DIGITS);
        INSPECTOR.validate(schema, copy3);
        assertEquals(Technique.FPE_DIGITS, copy3.get(Rule.key("cuentas", "cliente_dni")).getTechnique(),
                "la técnica del padre se propaga a la FK");
    }

    @Test
    void perfilSaludCambiaLasSugerencias() throws SQLException {
        MaskingProfile salud = MaskingProfiles.defaults().get(1);
        try (Connection c = ConnectionManager.openSource(source)) {
            Map<String, Rule> r = INSPECTOR.suggestRules(schema, new SourceDatabaseReaderDAO(c, source.getEngine()), salud);
            assertEquals(Technique.FPE_DIGITS, r.get(Rule.key("pacientes", "seguro")).getTechnique());
            assertEquals(Technique.SUBST_FULL_NAME, r.get(Rule.key("atenciones", "medico")).getTechnique());
            assertEquals(Technique.OBF_NUMBER, r.get(Rule.key("atenciones", "peso")).getTechnique());
        }
    }

    private static Map<String, Rule> copyRules() {
        Map<String, Rule> m = new HashMap<>();
        rules.forEach((k, r) -> m.put(k, new Rule(r.getTable(), r.getColumn(), r.getTechnique(), r.getSource(), r.getReason())));
        return m;
    }

    private static MaskingJobConfig config() {
        MaskingJobConfig cfg = new MaskingJobConfig();
        cfg.setSource(source);
        cfg.setSchema(schema);
        cfg.setTables(new ArrayList<>(schema.getTables().keySet()));
        cfg.setRules(copyRules());
        cfg.setUsername("test");
        return cfg;
    }

    @Test
    void dryRunNoModificaNadaYOmiteMezcla() throws SQLException {
        MaskingJobConfig cfg = config();
        cfg.setDryRunLimit(10);
        MaskingEngine engine = new MaskingEngine(new TransformerFactory("semilla-de-prueba"));
        List<RowPreview> previews = engine.executeDryRun(cfg);
        assertEquals(8, previews.size());
        RowPreview cuentas = previews.stream().filter(p -> p.getTable().equals("cuentas")).findFirst().orElseThrow();
        assertEquals(10, cuentas.getSampleSize());
        assertTrue(cuentas.getNotes().stream().anyMatch(n -> n.contains("RN07")));
    }

    @Test
    void pipelineCompletoConservaIntegridadReferencial() throws Exception {
        MaskingJobConfig cfg = config();
        Path out = tmp.resolve("salida.db");
        cfg.setDestination(ConnectionProfile.sqlite(ConnectionProfile.Kind.SQLITE_OUTPUT, out, "salida.db"));
        MaskingEngine engine = new MaskingEngine(new TransformerFactory("semilla-de-prueba"));
        JobResult job = new JobResult("test", source.describe(), cfg.getDestination().describe());
        engine.executePipeline(cfg, job);

        assertEquals(JobResult.State.COMPLETADO, job.getState(), job.getErrorMessage());
        assertEquals(schema.getTotalRows(), job.getRowsDone());
        assertEquals(0, job.getTotalOrphans(), "RNF005: 0 % de registros huérfanos");
        assertEquals(5, job.getOrphanChecks().size());
        assertTrue(job.getRowsPerMinute() >= 10_000, "RNF001: al menos 10 000 registros por minuto");

        try (Connection src = DriverManager.getConnection("jdbc:sqlite:" + demo);
                Connection dst = DriverManager.getConnection("jdbc:sqlite:" + out)) {
            // misma cantidad de filas al unir clientes y cuentas por la clave natural enmascarada
            String join = "SELECT COUNT(*) FROM cuentas c JOIN clientes k ON k.dni = c.cliente_dni";
            assertEquals(scalar(src, join), scalar(dst, join));

            // ningún DNI quedó igual al original
            Map<Long, String> srcDni = column(src, "SELECT id, dni FROM clientes");
            Map<Long, String> dstDni = column(dst, "SELECT id, dni FROM clientes");
            for (Map.Entry<Long, String> e : srcDni.entrySet()) {
                assertNotEquals(e.getValue(), dstDni.get(e.getKey()));
                assertTrue(dstDni.get(e.getKey()).matches("\\d{8}"));
            }

            // determinismo entre tablas: los empleados que también son clientes conservan el mismo DNI enmascarado
            Set<String> maskedClientDnis = new HashSet<>(dstDni.values());
            Map<Long, String> empDni = column(dst, "SELECT id, dni FROM empleados WHERE id <= 25");
            assertTrue(maskedClientDnis.containsAll(empDni.values()));

            // tarjetas válidas según Luhn
            for (String card : column(dst, "SELECT id, numero_tarjeta FROM tarjetas").values()) {
                assertTrue(FormatPreservingService.isValidLuhn(card), card);
            }

            // la mezcla conserva la suma total de saldos
            assertEquals(scalarDouble(src, "SELECT ROUND(SUM(saldo), 2) FROM cuentas"),
                    scalarDouble(dst, "SELECT ROUND(SUM(saldo), 2) FROM cuentas"), 0.01);

            // los correos originales no aparecen en el destino
            assertEquals(0L, scalar(dst, "SELECT COUNT(*) FROM clientes WHERE email LIKE '%@gmail.com' OR email LIKE '%@hotmail.com'"));
        }
    }

    private static long scalar(Connection c, String sql) throws SQLException {
        try (Statement st = c.createStatement(); ResultSet rs = st.executeQuery(sql)) {
            rs.next();
            return rs.getLong(1);
        }
    }

    private static double scalarDouble(Connection c, String sql) throws SQLException {
        try (Statement st = c.createStatement(); ResultSet rs = st.executeQuery(sql)) {
            rs.next();
            return rs.getDouble(1);
        }
    }

    private static Map<Long, String> column(Connection c, String sql) throws SQLException {
        Map<Long, String> m = new HashMap<>();
        try (Statement st = c.createStatement(); ResultSet rs = st.executeQuery(sql)) {
            while (rs.next()) {
                m.put(rs.getLong(1), rs.getString(2));
            }
        }
        return m;
    }
}
