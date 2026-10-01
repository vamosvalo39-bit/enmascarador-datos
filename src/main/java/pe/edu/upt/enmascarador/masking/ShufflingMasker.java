package pe.edu.upt.enmascarador.masking;

import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

/**
 * Mezcla (CP-05 / RF011): reparte aleatoriamente entre las filas los valores existentes de la columna. Conserva
 * exactamente el multiconjunto de valores (media, desviación estándar, mínimo y máximo), pero rompe la relación
 * fila-valor. No es determinista; por eso no se usa en claves (RN04) ni en Dry Run (RN07).
 */
public class ShufflingMasker implements ITransformer {

    private final List<Object> pool;
    private final Random random;
    private int next;

    public ShufflingMasker(List<Object> columnValues) {
        this(columnValues, new SecureRandom());
    }

    public ShufflingMasker(List<Object> columnValues, Random random) {
        this.pool = new ArrayList<>(columnValues);
        this.random = random;
        Collections.shuffle(this.pool, random);
    }

    /** Ignora el valor recibido y entrega el siguiente valor de la permutación. */
    @Override
    public Object transform(Object originalValue) {
        if (pool.isEmpty()) {
            return originalValue;
        }
        if (next < pool.size()) {
            return pool.get(next++);
        }
        // El origen cambió entre la lectura de valores y la copia: se elige un valor existente al azar
        return pool.get(random.nextInt(pool.size()));
    }
}
