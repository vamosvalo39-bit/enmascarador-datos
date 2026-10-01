package pe.edu.upt.enmascarador.service;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.util.Arrays;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/**
 * Núcleo del enmascaramiento determinista (RF009): HMAC-SHA256 con la semilla secreta MASKING_MASTER_SALT.
 *
 * <p>Un mismo valor original produce siempre el mismo valor enmascarado en todas las tablas donde aparezca, sin
 * guardar ninguna tabla de mapeo. Sin conocer la semilla no es posible recalcular la correspondencia.
 * El "dominio" separa los usos (p. ej. "SUBST_FIRST_NAME" y "FPE_DNI") para que no compartan salidas.
 */
public final class DeterministicHashService {

    private static final String ALGORITHM = "HmacSHA256";

    private final byte[] key;
    private final ThreadLocal<Mac> mac;

    public DeterministicHashService(String masterSalt) {
        if (masterSalt == null || masterSalt.isEmpty()) {
            throw new IllegalArgumentException("La semilla maestra no puede estar vacía");
        }
        this.key = masterSalt.getBytes(StandardCharsets.UTF_8);
        this.mac = ThreadLocal.withInitial(() -> {
            try {
                Mac m = Mac.getInstance(ALGORITHM);
                m.init(new SecretKeySpec(key, ALGORITHM));
                return m;
            } catch (GeneralSecurityException e) {
                throw new IllegalStateException("HMAC-SHA256 no disponible", e);
            }
        });
    }

    /** HMAC-SHA256(semilla, dominio || 0x00 || valor). */
    public byte[] hmac(String domain, String value) {
        Mac m = mac.get();
        m.reset();
        m.update(domain.getBytes(StandardCharsets.UTF_8));
        m.update((byte) 0);
        m.update(value.getBytes(StandardCharsets.UTF_8));
        return m.doFinal();
    }

    /** Semilla de 64 bits derivada del valor, usada para inicializar el generador de Datafaker. */
    public long seed(String domain, String value) {
        return ByteBuffer.wrap(hmac(domain, value)).getLong();
    }

    /** Entero uniforme en [min, max] derivado del valor. */
    public int intInRange(String domain, String value, int min, int max) {
        long range = (long) max - min + 1;
        long v = ByteBuffer.wrap(hmac(domain, value), 8, 8).getLong() & Long.MAX_VALUE;
        return (int) (min + (v % range));
    }

    /** Primeros {@code chars} caracteres hexadecimales del HMAC (sufijos únicos para correos). */
    public String hex(String domain, String value, int chars) {
        byte[] h = hmac(domain, value);
        StringBuilder sb = new StringBuilder();
        for (int i = 0; sb.length() < chars && i < h.length; i++) {
            sb.append(String.format("%02x", h[i]));
        }
        return sb.substring(0, Math.min(chars, sb.length()));
    }

    /** Deriva una sub-clave independiente (p. ej. la clave AES de FF1) a partir de la semilla. */
    public byte[] deriveKey(String label, int length) {
        byte[] h = hmac("KEY-DERIVATION", label);
        return Arrays.copyOf(h, length);
    }
}
