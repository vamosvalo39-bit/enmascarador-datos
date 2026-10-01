package pe.edu.upt.enmascarador.model;

/**
 * Técnicas de enmascaramiento disponibles. Todas son deterministas (mismo valor + misma semilla = mismo resultado)
 * salvo la mezcla (SHUFFLE), que es aleatoria y por eso no se permite en columnas clave (RN04) ni en Dry Run (RN07).
 */
public enum Technique {
    COPY(Family.NINGUNA, "Copiar sin cambios", "El valor se copia tal cual (claves sustitutas, datos no sensibles).", true),

    SUBST_FIRST_NAME(Family.SUSTITUCION, "Nombre", "Reemplaza por un nombre ficticio (Datafaker).", true),
    SUBST_LAST_NAME(Family.SUSTITUCION, "Apellido", "Reemplaza por un apellido ficticio (Datafaker).", true),
    SUBST_FULL_NAME(Family.SUSTITUCION, "Nombre completo", "Reemplaza por nombre y apellidos ficticios.", true),
    SUBST_EMAIL(Family.SUSTITUCION, "Correo electrónico",
            "Genera un correo ficticio con sufijo derivado del HMAC (evita colisiones en columnas UNIQUE).", true),
    SUBST_ADDRESS(Family.SUSTITUCION, "Dirección", "Reemplaza por una dirección ficticia.", true),
    SUBST_CITY(Family.SUSTITUCION, "Ciudad", "Reemplaza por una ciudad ficticia.", true),
    SUBST_COMPANY(Family.SUSTITUCION, "Empresa / razón social", "Reemplaza por una razón social ficticia.", true),
    SUBST_TEXT(Family.SUSTITUCION, "Texto libre", "Reemplaza textos (observaciones, diagnósticos) por frases ficticias.", true),

    FPE_DNI(Family.FORMATO_PRESERVADO, "DNI (FF1)",
            "Cifra los 8 dígitos con FF1 (NIST SP 800-38G). Biyectivo: no hay colisiones. Recalcula el dígito verificador si existe.", true),
    FPE_CARD(Family.FORMATO_PRESERVADO, "Tarjeta (FF1 + Luhn)",
            "Conserva el BIN (6 primeros dígitos), cifra los intermedios con FF1 y recalcula el dígito de Luhn.", true),
    FPE_DIGITS(Family.FORMATO_PRESERVADO, "Dígitos (teléfono, cuenta)",
            "Cifra los dígitos con FF1 conservando longitud, separadores y el primer dígito.", true),

    OBF_DATE(Family.OFUSCACION, "Fecha (± 180 días)",
            "Desplaza la fecha entre −180 y +180 días; el desplazamiento se deriva del HMAC del valor original.", true),
    OBF_NUMBER(Family.OFUSCACION, "Número (± 15 %)",
            "Multiplica por un factor entre 0.85 y 1.15 derivado del HMAC; conserva la escala decimal.", true),

    SHUFFLE(Family.MEZCLA, "Mezcla (shuffling)",
            "Permuta aleatoriamente los valores de la columna: conserva media y desviación estándar. No determinista.", false);

    /** Agrupación de técnicas según el informe de visión (CP-03 a CP-06). */
    public enum Family {
        NINGUNA("Sin enmascarar"),
        SUSTITUCION("Sustitución"),
        FORMATO_PRESERVADO("Formato preservado"),
        OFUSCACION("Ofuscación"),
        MEZCLA("Mezcla");

        private final String label;

        Family(String label) {
            this.label = label;
        }

        public String getLabel() {
            return label;
        }
    }

    private final Family family;
    private final String label;
    private final String description;
    private final boolean deterministic;

    Technique(Family family, String label, String description, boolean deterministic) {
        this.family = family;
        this.label = label;
        this.description = description;
        this.deterministic = deterministic;
    }

    public static Technique parse(String value) {
        if (value == null || value.isBlank()) {
            return COPY;
        }
        try {
            return Technique.valueOf(value.trim());
        } catch (IllegalArgumentException e) {
            return COPY;
        }
    }

    public Family getFamily() {
        return family;
    }

    public String getLabel() {
        return label;
    }

    public String getFullLabel() {
        return family == Family.NINGUNA ? label : family.getLabel() + " · " + label;
    }

    public String getDescription() {
        return description;
    }

    public boolean isDeterministic() {
        return deterministic;
    }

    public boolean isMasking() {
        return this != COPY;
    }

    public String getName() {
        return name();
    }
}
