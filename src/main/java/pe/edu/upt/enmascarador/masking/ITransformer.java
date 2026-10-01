package pe.edu.upt.enmascarador.masking;

/**
 * Estrategia de enmascaramiento para una columna (patrón Strategy del diagrama de clases).
 * Cada implementación se crea por columna, por lo que ya conoce su tipo y longitud máxima.
 * Los valores NULL siempre se conservan como NULL.
 */
@FunctionalInterface
public interface ITransformer {

    Object transform(Object originalValue);

    ITransformer IDENTITY = value -> value;
}
