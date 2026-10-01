package pe.edu.upt.enmascarador.model;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/** Perfil predefinido de enmascaramiento por rubro (Bancario, Salud, Retail) - RF006. */
public class MaskingProfile {

    /** Regla del perfil: si el nombre de la columna coincide con el patrón, se aplica la técnica. */
    public static class ProfileRule {
        private final String pattern;
        private final Technique technique;
        private final transient Pattern compiled;

        public ProfileRule(String pattern, Technique technique) {
            this.pattern = pattern;
            this.technique = technique;
            this.compiled = Pattern.compile(pattern, Pattern.CASE_INSENSITIVE);
        }

        public boolean matches(String normalizedColumnName) {
            return compiled.matcher(normalizedColumnName).find();
        }

        public String getPattern() {
            return pattern;
        }

        public Technique getTechnique() {
            return technique;
        }
    }

    private int id;
    private String code;
    private String name;
    private String description;
    private final List<ProfileRule> rules = new ArrayList<>();

    public MaskingProfile() {
    }

    public MaskingProfile(String code, String name, String description) {
        this.code = code;
        this.name = name;
        this.description = description;
    }

    public MaskingProfile rule(String pattern, Technique technique) {
        rules.add(new ProfileRule(pattern, technique));
        return this;
    }

    /** Primera regla que coincide con la columna, o null. */
    public ProfileRule match(String normalizedColumnName) {
        for (ProfileRule r : rules) {
            if (r.matches(normalizedColumnName)) {
                return r;
            }
        }
        return null;
    }

    public int getId() {
        return id;
    }

    public void setId(int id) {
        this.id = id;
    }

    public String getCode() {
        return code;
    }

    public void setCode(String code) {
        this.code = code;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public List<ProfileRule> getRules() {
        return rules;
    }
}
