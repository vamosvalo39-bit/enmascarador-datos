package pe.edu.upt.enmascarador.service;

import java.nio.charset.StandardCharsets;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.bouncycastle.crypto.fpe.FPEEngine;
import org.bouncycastle.crypto.fpe.FPEFF1Engine;
import org.bouncycastle.crypto.params.FPEParameters;
import org.bouncycastle.crypto.params.KeyParameter;

/**
 * Cifrado que preserva formato (RF008) con FF1 de NIST SP 800-38G (implementación de Bouncy Castle).
 *
 * <p>FF1 es una permutación con clave sobre las cadenas de dígitos de una longitud dada: dos valores distintos
 * nunca producen el mismo resultado, por lo que se respeta la unicidad (DNI, tarjetas) sin tablas de mapeo.
 * La clave AES-256 se deriva de la semilla maestra y nunca se almacena.
 */
public final class FormatPreservingService {

    /** NIST SP 800-38G Rev. 1 exige un dominio de al menos 1 000 000 de valores (6 dígitos en base 10). */
    static final int MIN_FF1_DIGITS = 6;

    private static final Pattern DNI_WITH_CHECK = Pattern.compile("^(\\d{8})([\\s-]?)([0-9A-Ka-k])$");
    private static final int[] DNI_WEIGHTS = {3, 2, 7, 6, 5, 4, 3, 2};
    private static final char[] DNI_CHECK_NUMBERS = {'6', '7', '8', '9', '0', '1', '1', '2', '3', '4', '5'};
    private static final char[] DNI_CHECK_LETTERS = {'K', 'A', 'B', 'C', 'D', 'E', 'F', 'G', 'H', 'I', 'J'};

    private final DeterministicHashService hashService;
    private final byte[] ff1Key;

    public FormatPreservingService(DeterministicHashService hashService) {
        this.hashService = hashService;
        this.ff1Key = hashService.deriveKey("FF1-AES-256", 32);
    }

    // ------------------------------------------------------------------ DNI

    /**
     * Enmascara un DNI peruano de 8 dígitos. Si el valor incluye el dígito de verificación (9.º carácter,
     * p. ej. "12345678-9" o "12345678K"), se recalcula para el nuevo número conservando su tipo (número o letra).
     */
    public String maskDni(String value) {
        String v = value.trim();
        if (v.matches("\\d{8}")) {
            return encryptDigits(v, "DNI", false);
        }
        Matcher m = DNI_WITH_CHECK.matcher(v);
        if (m.matches()) {
            String masked = encryptDigits(m.group(1), "DNI", false);
            boolean letter = Character.isLetter(m.group(3).charAt(0));
            return masked + m.group(2) + dniCheckCharacter(masked, letter);
        }
        return maskDigits(v);
    }

    /**
     * Dígito de verificación del DNI (algoritmo módulo 11 difundido públicamente: pesos 3,2,7,6,5,4,3,2).
     */
    public static char dniCheckCharacter(String eightDigits, boolean letter) {
        int sum = 0;
        for (int i = 0; i < 8; i++) {
            sum += (eightDigits.charAt(i) - '0') * DNI_WEIGHTS[i];
        }
        int key = 11 - (sum % 11);
        if (key == 11) {
            key = 0;
        }
        return letter ? DNI_CHECK_LETTERS[key] : DNI_CHECK_NUMBERS[key];
    }

    // ------------------------------------------------------------- Tarjetas

    /**
     * Enmascara un número de tarjeta (13 a 19 dígitos): conserva el BIN (6 primeros dígitos), cifra los dígitos
     * intermedios con FF1 y recalcula el dígito de control de Luhn (RN05). Se conservan espacios y guiones.
     */
    public String maskCard(String value) {
        String digits = value.replaceAll("\\D", "");
        if (digits.length() < 13 || digits.length() > 19) {
            return maskDigits(value);
        }
        String bin = digits.substring(0, 6);
        String middle = digits.substring(6, digits.length() - 1);
        String maskedMiddle = encryptDigits(middle, "CARD", false);
        String payload = bin + maskedMiddle;
        String newDigits = payload + luhnCheckDigit(payload);
        return reinsertDigits(value, newDigits);
    }

    /** Calcula el dígito de Luhn (módulo 10) que hace válido al número. */
    public static char luhnCheckDigit(String payload) {
        int sum = 0;
        boolean dbl = true;
        for (int i = payload.length() - 1; i >= 0; i--) {
            int d = payload.charAt(i) - '0';
            if (dbl) {
                d *= 2;
                if (d > 9) {
                    d -= 9;
                }
            }
            sum += d;
            dbl = !dbl;
        }
        return (char) ('0' + ((10 - (sum % 10)) % 10));
    }

    public static boolean isValidLuhn(String number) {
        String digits = number.replaceAll("\\D", "");
        if (digits.length() < 2) {
            return false;
        }
        return luhnCheckDigit(digits.substring(0, digits.length() - 1)) == digits.charAt(digits.length() - 1);
    }

    // ------------------------------------------------------- Dígitos genéricos

    /**
     * Enmascara cualquier valor con dígitos (teléfonos, cuentas, historias clínicas): conserva la longitud, los
     * separadores, el código de país (si empieza con "+") y el primer dígito (p. ej. el 9 de los celulares).
     */
    public String maskDigits(String value) {
        String digits = value.replaceAll("\\D", "");
        if (digits.isEmpty()) {
            return value;
        }
        int keep = 1;
        String trimmed = value.trim();
        if (trimmed.startsWith("+")) {
            Matcher cc = Pattern.compile("^\\+(\\d{1,3})\\D").matcher(trimmed);
            keep = cc.find() ? cc.group(1).length() + 1 : Math.min(3, digits.length());
        }
        keep = Math.min(keep, digits.length());
        String head = digits.substring(0, keep);
        String tail = digits.substring(keep);
        String masked = head + (tail.isEmpty() ? "" : encryptDigits(tail, "DIGITS", false));
        return reinsertDigits(value, masked);
    }

    /** Variante para columnas numéricas (BIGINT/INTEGER): evita ceros a la izquierda para no perder dígitos. */
    public String maskNumericDigits(String digits, String domain) {
        if (digits.length() <= 1) {
            return digits;
        }
        return encryptDigits(digits, domain, true);
    }

    // ------------------------------------------------------------ FF1 núcleo

    /**
     * Cifra una cadena de dígitos con FF1 (radix 10). Si la cadena es demasiado corta para FF1 se usa una
     * sustitución derivada del HMAC (determinista, pero sin garantía de unicidad).
     *
     * @param noLeadingZero aplica "cycle walking" hasta obtener un resultado que no empiece en 0.
     */
    public String encryptDigits(String digits, String domain, boolean noLeadingZero) {
        if (digits.length() < MIN_FF1_DIGITS) {
            return hmacDigits(digits, domain, noLeadingZero);
        }
        String current = digits;
        for (int i = 0; i < 100; i++) {
            current = ff1(current, domain);
            if (!noLeadingZero || current.charAt(0) != '0') {
                return current;
            }
        }
        return '1' + current.substring(1);
    }

    private String ff1(String digits, String domain) {
        byte[] in = new byte[digits.length()];
        for (int i = 0; i < in.length; i++) {
            in[i] = (byte) (digits.charAt(i) - '0');
        }
        byte[] out = new byte[in.length];
        FPEEngine engine = new FPEFF1Engine();
        engine.init(true, new FPEParameters(new KeyParameter(ff1Key), 10, domain.getBytes(StandardCharsets.UTF_8)));
        engine.processBlock(in, 0, in.length, out, 0);
        StringBuilder sb = new StringBuilder(out.length);
        for (byte b : out) {
            sb.append((char) ('0' + b));
        }
        return sb.toString();
    }

    private String hmacDigits(String digits, String domain, boolean noLeadingZero) {
        byte[] h = hashService.hmac("SHORT-" + domain, digits);
        StringBuilder sb = new StringBuilder(digits.length());
        for (int i = 0; i < digits.length(); i++) {
            int d = (h[i % h.length] & 0xFF) % 10;
            if (i == 0 && noLeadingZero && d == 0) {
                d = 1 + (h[(i + 7) % h.length] & 0xFF) % 9;
            }
            sb.append((char) ('0' + d));
        }
        return sb.toString();
    }

    /** Reemplaza los dígitos del valor original por los nuevos, conservando el resto de caracteres. */
    private static String reinsertDigits(String original, String newDigits) {
        StringBuilder sb = new StringBuilder(original.length());
        int j = 0;
        for (int i = 0; i < original.length(); i++) {
            char c = original.charAt(i);
            if (Character.isDigit(c) && j < newDigits.length()) {
                sb.append(newDigits.charAt(j++));
            } else {
                sb.append(c);
            }
        }
        return sb.toString();
    }
}
