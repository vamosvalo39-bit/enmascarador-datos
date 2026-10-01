package pe.edu.upt.enmascarador.masking;

import java.util.Locale;
import pe.edu.upt.enmascarador.model.ColumnInfo;
import pe.edu.upt.enmascarador.model.Technique;
import pe.edu.upt.enmascarador.service.DeterministicHashService;
import pe.edu.upt.enmascarador.service.FakeDataGeneratorService;

/** Sustitución determinista por datos ficticios de Datafaker (CP-03). */
public class SubstitutionMasker implements ITransformer {

    private final Technique technique;
    private final ColumnInfo column;
    private final DeterministicHashService hash;
    private final FakeDataGeneratorService faker;

    public SubstitutionMasker(Technique technique, ColumnInfo column, DeterministicHashService hash,
            FakeDataGeneratorService faker) {
        this.technique = technique;
        this.column = column;
        this.hash = hash;
        this.faker = faker;
    }

    @Override
    public Object transform(Object originalValue) {
        if (originalValue == null) {
            return null;
        }
        String original = originalValue.toString().trim();
        if (original.isEmpty()) {
            return originalValue;
        }
        String key = technique == Technique.SUBST_EMAIL ? original.toLowerCase(Locale.ROOT) : original;
        long seed = hash.seed(technique.name(), key);
        int max = column != null && column.isText() && column.getSize() > 0 && column.getSize() < 100000
                ? column.getSize() : 0;
        String result = switch (technique) {
            case SUBST_FIRST_NAME -> faker.firstName(seed);
            case SUBST_LAST_NAME -> faker.lastName(seed);
            case SUBST_FULL_NAME -> faker.fullName(seed);
            case SUBST_EMAIL -> faker.email(seed, hash.hex("EMAIL-SUFFIX", key, 6), max);
            case SUBST_ADDRESS -> faker.address(seed);
            case SUBST_CITY -> faker.city(seed);
            case SUBST_COMPANY -> faker.company(seed);
            case SUBST_TEXT -> faker.sentence(seed);
            default -> original;
        };
        if (max > 0 && result.length() > max) {
            result = result.substring(0, max);
        }
        return result;
    }
}
