package pe.edu.upt.enmascarador.masking;

import java.util.List;
import java.util.function.Supplier;
import pe.edu.upt.enmascarador.model.ColumnInfo;
import pe.edu.upt.enmascarador.model.Technique;
import pe.edu.upt.enmascarador.service.DeterministicHashService;
import pe.edu.upt.enmascarador.service.FakeDataGeneratorService;
import pe.edu.upt.enmascarador.service.FormatPreservingService;

/** Crea la estrategia {@link ITransformer} adecuada para cada técnica y columna. */
public class TransformerFactory {

    private final DeterministicHashService hash;
    private final FormatPreservingService fpe;
    private final FakeDataGeneratorService faker;

    public TransformerFactory(String masterSalt) {
        this.hash = new DeterministicHashService(masterSalt);
        this.fpe = new FormatPreservingService(hash);
        this.faker = new FakeDataGeneratorService();
    }

    /**
     * @param shuffleValues proveedor de los valores de la columna; solo se usa para la técnica SHUFFLE.
     */
    public ITransformer create(Technique technique, ColumnInfo column, Supplier<List<Object>> shuffleValues) {
        return switch (technique.getFamily()) {
            case NINGUNA -> ITransformer.IDENTITY;
            case SUSTITUCION -> new SubstitutionMasker(technique, column, hash, faker);
            case FORMATO_PRESERVADO -> new FpeFf1Masker(technique, column, fpe);
            case OFUSCACION -> new DeterministicHmacMasker(technique, hash);
            case MEZCLA -> shuffleValues == null ? ITransformer.IDENTITY : new ShufflingMasker(shuffleValues.get());
        };
    }

    public ITransformer create(Technique technique, ColumnInfo column) {
        return create(technique, column, null);
    }

    public DeterministicHashService getHashService() {
        return hash;
    }

    public FormatPreservingService getFormatPreservingService() {
        return fpe;
    }
}
