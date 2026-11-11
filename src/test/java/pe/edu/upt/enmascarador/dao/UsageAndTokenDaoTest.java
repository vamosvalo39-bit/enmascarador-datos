package pe.edu.upt.enmascarador.dao;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import pe.edu.upt.enmascarador.model.ApiToken;
import pe.edu.upt.enmascarador.model.ExecutionDetail;
import pe.edu.upt.enmascarador.model.ExecutionRecord;
import pe.edu.upt.enmascarador.model.RoleEnum;
import pe.edu.upt.enmascarador.model.UsageStats;

/** Estadísticas del dashboard de utilización y tokens de la API sobre una BD interna SQLite real. */
class UsageAndTokenDaoTest {

    @TempDir
    static Path tmp;

    static AppDatabase db;

    @BeforeAll
    static void setUp() throws Exception {
        db = new AppDatabase("jdbc:sqlite:" + tmp.resolve("app.db"), null, null);
        db.initSchema();
        UserAccountDAO users = new UserAccountDAO(db);
        users.create("admin", "Administrador", "Admin#2026", RoleEnum.ADMIN);
        users.create("dev", "Desarrollador", "Dev#2026", RoleEnum.DEVELOPER);
        AuditExecutionLogDAO audit = new AuditExecutionLogDAO(db);
        String today = LocalDate.now() + " 10:00:00";
        String yesterday = LocalDate.now().minusDays(1) + " 09:00:00";
        audit.insert(record("admin", "EJECUCION", "COMPLETADO", "SQLITE", 12_180, 0, 2_300_000, today,
                "clientes", "dni:FPE_DNI; nombres:SUBST_FIRST_NAME; email:SUBST_EMAIL"));
        audit.insert(record("dev", "DRY_RUN", "COMPLETADO", "POSTGRESQL", 40, 0, 0, today,
                "clientes", "dni:FPE_DNI; saldo:SHUFFLE"));
        audit.insert(record("dev", "DRY_RUN", "ERROR", "MYSQL", 0, 0, 0, yesterday, null, null));
        audit.insert(record("admin", "EJECUCION", "COMPLETADO", "SQLITE", 500, 0, 1_000_000,
                LocalDate.now().minusDays(60) + " 08:00:00", "cuentas", "numero_cuenta:FPE_DIGITS"));
    }

    @AfterAll
    static void tearDown() {
        db.close();
    }

    private static ExecutionRecord record(String user, String mode, String status, String engine, long rows, long orphans,
            long rowsPerMinute, String start, String table, String columns) {
        ExecutionRecord r = new ExecutionRecord();
        r.setUsername(user);
        r.setMode(mode);
        r.setStatus(status);
        r.setSourceEngine(engine);
        r.setSource("demo");
        r.setProfile("Bancario");
        r.setTables(table == null ? 0 : 1);
        r.setRows(rows);
        r.setOrphans(orphans);
        r.setRowsPerMinute(rowsPerMinute);
        r.setStartedAt(start);
        r.setFinishedAt(start);
        if (table != null) {
            r.getDetails().add(new ExecutionDetail(table, rows, columns, "OK", 10));
        }
        return r;
    }

    @Test
    void estadisticasDelPeriodoExcluyenLoAntiguo() throws Exception {
        UsageStats st = new UsageStatsDAO(db).load(30);
        Map<String, Object> k = st.getKpis();
        assertEquals(3L, k.get("ejecuciones"), "la ejecución de hace 60 días queda fuera de los 30 días");
        assertEquals(2L, k.get("dryRuns"));
        assertEquals(1L, k.get("definitivas"));
        assertEquals(1L, k.get("errores"));
        assertEquals(12_180L, k.get("filasEnmascaradas"));
        assertEquals(0L, k.get("huerfanos"));
        assertEquals(2_300_000L, k.get("filasPorMinuto"));
        assertEquals(2L, k.get("usuariosActivos"));
        assertEquals(66.7, (double) k.get("tasaExito"), 0.01);

        assertEquals(30, st.getByDay().size(), "un punto por día, incluidos los días sin uso");
        Map<String, Object> hoy = st.getByDay().get(29);
        assertEquals(LocalDate.now().toString(), hoy.get("fecha"));
        assertEquals(1L, hoy.get("dryRuns"));
        assertEquals(1L, hoy.get("definitivas"));
        assertEquals(1L, st.getByDay().get(28).get("errores"));

        Map<String, Long> tecnicas = st.getByTechnique().stream()
                .collect(java.util.stream.Collectors.toMap(m -> (String) m.get("nombre"), m -> (Long) m.get("columnas")));
        assertEquals(2L, tecnicas.get("Formato preservado"), "dni en la ejecución y en el Dry Run");
        assertEquals(2L, tecnicas.get("Sustitución"));
        assertEquals(1L, tecnicas.get("Mezcla"));

        assertEquals(3, st.getByEngine().size());
        assertEquals("clientes", st.getTopTables().get(0).get("tabla"));
        assertEquals(2, st.getByUser().size());
        assertTrue(new UsageStatsDAO(db).load(90).getKpis().get("ejecuciones").equals(4L));
    }

    @Test
    void tokenSoloSeGuardaComoHashYSePuedeRevocar() throws Exception {
        ApiTokenDAO dao = new ApiTokenDAO(db);
        String token = dao.create("dev", "VS Code");
        assertTrue(token.startsWith(ApiTokenDAO.TOKEN_PREFIX));
        assertTrue(token.length() > 40);
        assertEquals("dev", dao.authenticate(token));
        assertNull(dao.authenticate(token + "x"));
        assertNull(dao.authenticate("otro-formato"));
        assertNull(dao.authenticate(null));

        List<ApiToken> list = dao.list("dev");
        assertEquals(1, list.size());
        assertEquals(token.substring(0, 10), list.get(0).getPrefix());
        assertNotEquals(null, list.get(0).getLastUsedAt(), "authenticate registra el último uso");

        assertFalse(dao.revoke("admin", list.get(0).getId()), "un usuario no revoca tokens ajenos");
        assertTrue(dao.revoke("dev", list.get(0).getId()));
        assertNull(dao.authenticate(token));
    }

    @Test
    void limiteDeTokensPorUsuario() throws Exception {
        ApiTokenDAO dao = new ApiTokenDAO(db);
        for (int i = 0; i < 10; i++) {
            dao.create("admin", "t" + i);
        }
        assertThrows(IllegalStateException.class, () -> dao.create("admin", "uno más"));
        assertEquals(64, ApiTokenDAO.sha256("x").length());
    }
}
