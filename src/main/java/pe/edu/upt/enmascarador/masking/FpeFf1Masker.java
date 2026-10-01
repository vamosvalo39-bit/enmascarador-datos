package pe.edu.upt.enmascarador.masking;

import java.math.BigDecimal;
import java.math.BigInteger;
import pe.edu.upt.enmascarador.model.ColumnInfo;
import pe.edu.upt.enmascarador.model.Technique;
import pe.edu.upt.enmascarador.service.FormatPreservingService;

/** Enmascaramiento con formato preservado mediante FF1 (CP-06): DNI, tarjetas y dígitos genéricos. */
public class FpeFf1Masker implements ITransformer {

    private final Technique technique;
    private final ColumnInfo column;
    private final FormatPreservingService fpe;

    public FpeFf1Masker(Technique technique, ColumnInfo column, FormatPreservingService fpe) {
        this.technique = technique;
        this.column = column;
        this.fpe = fpe;
    }

    @Override
    public Object transform(Object originalValue) {
        if (originalValue == null) {
            return null;
        }
        if (originalValue instanceof Number number) {
            return transformNumber(number);
        }
        String original = originalValue.toString();
        if (original.isBlank()) {
            return originalValue;
        }
        return switch (technique) {
            case FPE_DNI -> fpe.maskDni(original);
            case FPE_CARD -> fpe.maskCard(original);
            default -> fpe.maskDigits(original);
        };
    }

    /** Columnas numéricas (p. ej. DNI guardado como INTEGER): se cifra el valor absoluto y se mantiene el tipo. */
    private Object transformNumber(Number number) {
        BigInteger value;
        if (number instanceof BigDecimal bd) {
            if (bd.scale() > 0 && bd.stripTrailingZeros().scale() > 0) {
                return number;
            }
            value = bd.toBigInteger();
        } else if (number instanceof Double || number instanceof Float) {
            return number;
        } else {
            value = BigInteger.valueOf(number.longValue());
        }
        boolean negative = value.signum() < 0;
        String digits = value.abs().toString();
        String masked = digits;
        if (technique == Technique.FPE_CARD && digits.length() >= 13 && digits.length() <= 19) {
            masked = fpe.maskCard(digits);
        } else {
            masked = fpe.maskNumericDigits(digits, technique == Technique.FPE_DNI ? "DNI" : "DIGITS");
        }
        BigInteger result = new BigInteger(masked);
        if (negative) {
            result = result.negate();
        }
        if (number instanceof Integer) {
            return result.bitLength() < 32 ? result.intValue() : number;
        }
        if (number instanceof Long) {
            return result.bitLength() < 64 ? result.longValue() : number;
        }
        if (number instanceof Short) {
            return result.bitLength() < 16 ? result.shortValue() : number;
        }
        if (number instanceof BigDecimal) {
            return new BigDecimal(result);
        }
        return result.bitLength() < 64 ? result.longValue() : number;
    }

    public ColumnInfo getColumn() {
        return column;
    }
}
