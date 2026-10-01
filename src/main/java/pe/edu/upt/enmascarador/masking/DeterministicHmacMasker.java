package pe.edu.upt.enmascarador.masking;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import pe.edu.upt.enmascarador.model.Technique;
import pe.edu.upt.enmascarador.service.DeterministicHashService;

/**
 * Ofuscación determinista (CP-04): desplaza fechas y perturba números con valores derivados del HMAC del valor
 * original. No es reversible sin la semilla.
 */
public class DeterministicHmacMasker implements ITransformer {

    public static final int MAX_DAYS_SHIFT = 180;
    private static final Pattern ISO_DATE = Pattern.compile("^(\\d{4}-\\d{2}-\\d{2})(.*)$");
    private static final Pattern DMY_DATE = Pattern.compile("^(\\d{2})/(\\d{2})/(\\d{4})(.*)$");

    private final Technique technique;
    private final DeterministicHashService hash;

    public DeterministicHmacMasker(Technique technique, DeterministicHashService hash) {
        this.technique = technique;
        this.hash = hash;
    }

    @Override
    public Object transform(Object originalValue) {
        if (originalValue == null) {
            return null;
        }
        return technique == Technique.OBF_DATE ? shiftDate(originalValue) : perturbNumber(originalValue);
    }

    // ---------------------------------------------------------------- fechas

    private int daysFor(LocalDate date) {
        int days = hash.intInRange("OBF_DATE", date.toString(), -MAX_DAYS_SHIFT, MAX_DAYS_SHIFT - 1);
        return days >= 0 ? days + 1 : days; // nunca 0: la fecha siempre cambia
    }

    private Object shiftDate(Object value) {
        if (value instanceof java.sql.Date d) {
            LocalDate ld = d.toLocalDate();
            return java.sql.Date.valueOf(ld.plusDays(daysFor(ld)));
        }
        if (value instanceof Timestamp ts) {
            LocalDateTime ldt = ts.toLocalDateTime();
            return Timestamp.valueOf(ldt.plusDays(daysFor(ldt.toLocalDate())));
        }
        if (value instanceof LocalDate ld) {
            return ld.plusDays(daysFor(ld));
        }
        if (value instanceof LocalDateTime ldt) {
            return ldt.plusDays(daysFor(ldt.toLocalDate()));
        }
        if (value instanceof java.util.Date d) {
            LocalDate ld = new java.sql.Date(d.getTime()).toLocalDate();
            return new java.util.Date(d.getTime() + daysFor(ld) * 86_400_000L);
        }
        if (value instanceof Number n) {
            // SQLite puede guardar fechas como milisegundos desde 1970
            LocalDate ld = new java.sql.Date(n.longValue()).toLocalDate();
            return n.longValue() + daysFor(ld) * 86_400_000L;
        }
        String s = value.toString().trim();
        Matcher iso = ISO_DATE.matcher(s);
        if (iso.matches()) {
            try {
                LocalDate ld = LocalDate.parse(iso.group(1));
                return ld.plusDays(daysFor(ld)) + iso.group(2);
            } catch (RuntimeException e) {
                return value;
            }
        }
        Matcher dmy = DMY_DATE.matcher(s);
        if (dmy.matches()) {
            try {
                LocalDate ld = LocalDate.of(Integer.parseInt(dmy.group(3)), Integer.parseInt(dmy.group(2)),
                        Integer.parseInt(dmy.group(1)));
                return ld.plusDays(daysFor(ld)).format(DateTimeFormatter.ofPattern("dd/MM/yyyy")) + dmy.group(4);
            } catch (RuntimeException e) {
                return value;
            }
        }
        return value;
    }

    // --------------------------------------------------------------- números

    private BigDecimal factorFor(BigDecimal value) {
        int bp = hash.intInRange("OBF_NUMBER", value.stripTrailingZeros().toPlainString(), -1500, 1500);
        if (bp == 0) {
            bp = 700;
        }
        return BigDecimal.ONE.add(BigDecimal.valueOf(bp, 4)); // entre 0.85 y 1.15
    }

    private Object perturbNumber(Object value) {
        if (value instanceof BigDecimal bd) {
            return bd.multiply(factorFor(bd)).setScale(Math.max(bd.scale(), 0), RoundingMode.HALF_UP);
        }
        if (value instanceof Integer i) {
            return BigDecimal.valueOf(i).multiply(factorFor(BigDecimal.valueOf(i)))
                    .setScale(0, RoundingMode.HALF_UP).intValue();
        }
        if (value instanceof Long l) {
            return BigDecimal.valueOf(l).multiply(factorFor(BigDecimal.valueOf(l)))
                    .setScale(0, RoundingMode.HALF_UP).longValue();
        }
        if (value instanceof Short s) {
            return BigDecimal.valueOf(s).multiply(factorFor(BigDecimal.valueOf(s)))
                    .setScale(0, RoundingMode.HALF_UP).shortValue();
        }
        if (value instanceof Double || value instanceof Float) {
            BigDecimal bd = BigDecimal.valueOf(((Number) value).doubleValue());
            double r = bd.multiply(factorFor(bd)).setScale(2, RoundingMode.HALF_UP).doubleValue();
            return value instanceof Float ? (Object) (float) r : (Object) r;
        }
        String s = value.toString().trim();
        try {
            BigDecimal bd = new BigDecimal(s);
            return bd.multiply(factorFor(bd)).setScale(Math.max(bd.scale(), 0), RoundingMode.HALF_UP).toPlainString();
        } catch (NumberFormatException e) {
            return value;
        }
    }
}
