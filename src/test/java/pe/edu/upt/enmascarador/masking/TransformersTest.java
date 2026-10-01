package pe.edu.upt.enmascarador.masking;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.sql.Types;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;
import org.junit.jupiter.api.Test;
import pe.edu.upt.enmascarador.model.ColumnInfo;
import pe.edu.upt.enmascarador.model.Technique;

class TransformersTest {

    private final TransformerFactory factory = new TransformerFactory("semilla-de-prueba");
    private final ColumnInfo text = new ColumnInfo("valor", Types.VARCHAR, "VARCHAR", 120);

    @Test
    void sustitucionEsDeterministaEntreInstancias() {
        ITransformer a = factory.create(Technique.SUBST_FIRST_NAME, text);
        ITransformer b = new TransformerFactory("semilla-de-prueba").create(Technique.SUBST_FIRST_NAME, text);
        assertEquals(a.transform("Ana"), b.transform("Ana"));
        assertNotEquals("Ana", a.transform("Ana"));
    }

    @Test
    void nullSeConservaEnTodasLasTecnicas() {
        for (Technique t : Technique.values()) {
            assertNull(factory.create(t, text, List::of).transform(null), t.name());
        }
    }

    @Test
    void correoTieneFormatoValidoYDominioDePrueba() {
        ITransformer email = factory.create(Technique.SUBST_EMAIL, text);
        String masked = (String) email.transform("ana.martinez@banco.com");
        assertTrue(masked.matches("^[a-z0-9.]+@(pruebas\\.com|ejemplo\\.pe|demo\\.test)$"), masked);
        assertEquals(masked, email.transform("ANA.MARTINEZ@banco.com"), "el correo no distingue mayúsculas");
    }

    @Test
    void correosDistintosNoColisionan() {
        ITransformer email = factory.create(Technique.SUBST_EMAIL, text);
        Set<Object> out = new HashSet<>();
        for (int i = 0; i < 5000; i++) {
            out.add(email.transform("usuario" + i + "@empresa.com"));
        }
        assertEquals(5000, out.size());
    }

    @Test
    void sustitucionRespetaLongitudDeColumna() {
        ColumnInfo small = new ColumnInfo("nombre", Types.VARCHAR, "VARCHAR", 5);
        String masked = (String) factory.create(Technique.SUBST_FULL_NAME, small).transform("Carlos Raí Jimenez Laura");
        assertTrue(masked.length() <= 5);
    }

    @Test
    void fechaSeDesplazaComoMaximo180Dias() {
        ITransformer date = factory.create(Technique.OBF_DATE, text);
        for (int i = 0; i < 500; i++) {
            LocalDate original = LocalDate.of(1980, 1, 1).plusDays(i * 37L);
            LocalDate masked = LocalDate.parse((String) date.transform(original.toString()));
            long diff = Math.abs(ChronoUnit.DAYS.between(original, masked));
            assertTrue(diff >= 1 && diff <= 180, "desplazamiento " + diff);
        }
        java.sql.Date sql = java.sql.Date.valueOf("1990-05-12");
        assertEquals(date.transform("1990-05-12"), ((java.sql.Date) date.transform(sql)).toLocalDate().toString(),
                "la misma fecha en texto o DATE se desplaza igual");
    }

    @Test
    void numeroSeOfuscaDentroDel15PorCiento() {
        ITransformer num = factory.create(Technique.OBF_NUMBER, text);
        BigDecimal original = new BigDecimal("2500.00");
        BigDecimal masked = (BigDecimal) num.transform(original);
        assertEquals(2, masked.scale());
        double ratio = masked.doubleValue() / original.doubleValue();
        assertTrue(ratio >= 0.85 && ratio <= 1.15, "ratio " + ratio);
        assertTrue(num.transform(1500) instanceof Integer);
    }

    @Test
    void mezclaConservaElMulticonjuntoDeValores() {
        List<Object> values = new ArrayList<>();
        Random r = new Random(1);
        for (int i = 0; i < 1000; i++) {
            values.add(BigDecimal.valueOf(1000 + r.nextInt(9000)));
        }
        ShufflingMasker masker = new ShufflingMasker(values, new Random(7));
        List<Object> out = new ArrayList<>();
        for (Object v : values) {
            out.add(masker.transform(v));
        }
        List<Object> a = new ArrayList<>(values);
        List<Object> b = new ArrayList<>(out);
        a.sort(null);
        b.sort(null);
        assertEquals(a, b, "mismos valores: igual media y desviación estándar");
        assertNotEquals(values, out, "pero en otro orden");
    }

    @Test
    void dniNumericoConservaTipoYLongitud() {
        ColumnInfo intCol = new ColumnInfo("dni", Types.INTEGER, "INTEGER", 10);
        Object masked = factory.create(Technique.FPE_DNI, intCol).transform(45678912);
        assertTrue(masked instanceof Integer);
        assertEquals(8, masked.toString().length());
    }
}
