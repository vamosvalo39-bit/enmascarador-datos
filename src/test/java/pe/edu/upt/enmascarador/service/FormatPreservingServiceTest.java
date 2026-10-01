package pe.edu.upt.enmascarador.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashSet;
import java.util.Set;
import org.junit.jupiter.api.Test;

class FormatPreservingServiceTest {

    private final FormatPreservingService fpe = new FormatPreservingService(new DeterministicHashService("semilla-de-prueba"));

    @Test
    void dniConservaFormatoYEsDeterminista() {
        String masked = fpe.maskDni("12345678");
        assertTrue(masked.matches("\\d{8}"), "debe tener 8 dígitos: " + masked);
        assertNotEquals("12345678", masked);
        assertEquals(masked, fpe.maskDni("12345678"), "mismo valor + misma semilla = mismo resultado");
    }

    @Test
    void dniConCerosALaIzquierdaConservaLongitud() {
        assertTrue(fpe.maskDni("00012345").matches("\\d{8}"));
    }

    @Test
    void ff1NoGeneraColisiones() {
        Set<String> outputs = new HashSet<>();
        for (int i = 0; i < 20_000; i++) {
            outputs.add(fpe.maskDni(String.format("%08d", 40_000_000 + i)));
        }
        assertEquals(20_000, outputs.size(), "FF1 es una permutación: no debe haber DNIs repetidos");
    }

    @Test
    void dniConDigitoVerificadorLoRecalcula() {
        String original = "12345678-" + FormatPreservingService.dniCheckCharacter("12345678", false);
        String masked = fpe.maskDni(original);
        assertTrue(masked.matches("\\d{8}-\\d"), masked);
        assertEquals(FormatPreservingService.dniCheckCharacter(masked.substring(0, 8), false), masked.charAt(9));

        String withLetter = fpe.maskDni("12345678K");
        assertTrue(withLetter.matches("\\d{8}[A-K]"), withLetter);
        assertEquals(FormatPreservingService.dniCheckCharacter(withLetter.substring(0, 8), true), withLetter.charAt(8));
    }

    @Test
    void tarjetaConservaBinYCumpleLuhn() {
        String card = "4557880123456789".substring(0, 15);
        card = card + FormatPreservingService.luhnCheckDigit(card);
        String masked = fpe.maskCard(card);
        assertEquals(16, masked.length());
        assertTrue(masked.startsWith("455788"), "conserva el BIN");
        assertTrue(FormatPreservingService.isValidLuhn(masked), "RN05: debe pasar Luhn");
        assertNotEquals(card, masked);
    }

    @Test
    void tarjetaConSeparadoresLosConserva() {
        String masked = fpe.maskCard("4557 8801 2345 6787");
        assertTrue(masked.matches("4557 88\\d\\d \\d{4} \\d{4}"), masked);
        assertTrue(FormatPreservingService.isValidLuhn(masked));
    }

    @Test
    void telefonoConservaPrimerDigitoYFormato() {
        String masked = fpe.maskDigits("987654321");
        assertTrue(masked.matches("9\\d{8}"), masked);
        String intl = fpe.maskDigits("+51 987 654 321");
        assertTrue(intl.matches("\\+51 \\d{3} \\d{3} \\d{3}"), intl);
    }

    @Test
    void semillaDistintaProduceResultadoDistinto() {
        FormatPreservingService other = new FormatPreservingService(new DeterministicHashService("otra-semilla"));
        assertNotEquals(fpe.maskDni("12345678"), other.maskDni("12345678"));
    }

    @Test
    void luhnValidaNumerosConocidos() {
        assertTrue(FormatPreservingService.isValidLuhn("4111111111111111"));
        assertTrue(!FormatPreservingService.isValidLuhn("4111111111111112"));
    }
}
