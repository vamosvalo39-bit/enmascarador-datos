package pe.edu.upt.enmascarador.service;

import java.text.Normalizer;
import java.util.Locale;
import java.util.Random;
import net.datafaker.Faker;

/**
 * Generación de datos ficticios realistas con Datafaker (RF007).
 *
 * <p>Para que la sustitución sea determinista, el generador aleatorio de Datafaker se reinicia con una semilla
 * derivada del HMAC del valor original antes de cada generación. Cada hilo tiene su propia instancia de Faker.
 */
public final class FakeDataGeneratorService {

    private static final Locale LOCALE = Locale.forLanguageTag("es");
    private static final String[] TEST_DOMAINS = {"pruebas.com", "ejemplo.pe", "demo.test"};

    private static final class SeededFaker {
        private final Random random = new Random(0);
        private final Faker faker = new Faker(LOCALE, random);
    }

    private final ThreadLocal<SeededFaker> fakers = ThreadLocal.withInitial(SeededFaker::new);

    private Faker faker(long seed) {
        SeededFaker sf = fakers.get();
        sf.random.setSeed(seed);
        return sf.faker;
    }

    public String firstName(long seed) {
        return faker(seed).name().firstName();
    }

    public String lastName(long seed) {
        return faker(seed).name().lastName();
    }

    public String fullName(long seed) {
        Faker f = faker(seed);
        return f.name().firstName() + " " + f.name().lastName() + " " + f.name().lastName();
    }

    public String address(long seed) {
        return faker(seed).address().streetAddress();
    }

    public String city(long seed) {
        return faker(seed).address().city();
    }

    public String company(long seed) {
        return faker(seed).company().name();
    }

    public String sentence(long seed) {
        return faker(seed).lorem().sentence(6);
    }

    /**
     * Correo ficticio: nombre.apellido + sufijo hexadecimal derivado del HMAC del correo original. El sufijo hace
     * que dos correos distintos casi nunca coincidan, lo que permite usarlo en columnas UNIQUE.
     */
    public String email(long seed, String uniqueSuffix, int maxLength) {
        Faker f = faker(seed);
        String first = slug(f.name().firstName());
        String last = slug(f.name().lastName());
        String domain = TEST_DOMAINS[(int) Math.floorMod(seed, (long) TEST_DOMAINS.length)];
        String email = first + "." + last + "." + uniqueSuffix + "@" + domain;
        if (maxLength > 0 && email.length() > maxLength) {
            email = first.charAt(0) + last + uniqueSuffix + "@" + domain;
            if (email.length() > maxLength) {
                email = uniqueSuffix + "@" + domain;
            }
        }
        return email;
    }

    /** Quita tildes y caracteres no alfanuméricos: "Martínez" → "martinez". */
    static String slug(String s) {
        String n = Normalizer.normalize(s, Normalizer.Form.NFD).replaceAll("\\p{M}", "");
        n = n.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]", "");
        return n.isEmpty() ? "usuario" : n;
    }
}
