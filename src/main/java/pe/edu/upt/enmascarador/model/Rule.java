package pe.edu.upt.enmascarador.model;

/** Regla de enmascaramiento asignada a una columna. */
public class Rule {

    /** Origen de la regla, para mostrar al usuario por qué se sugirió. */
    public enum Source {
        AUTO("Detección automática"),
        PROFILE("Perfil"),
        MANUAL("Manual"),
        PROPAGATED("Propagada por FK"),
        DEFAULT("Por defecto");

        private final String label;

        Source(String label) {
            this.label = label;
        }

        public String getLabel() {
            return label;
        }
    }

    private String table;
    private String column;
    private Technique technique;
    private Source source;
    private String reason;

    public Rule() {
    }

    public Rule(String table, String column, Technique technique, Source source, String reason) {
        this.table = table;
        this.column = column;
        this.technique = technique;
        this.source = source;
        this.reason = reason;
    }

    public static String key(String table, String column) {
        return table + "." + column;
    }

    public String getKey() {
        return key(table, column);
    }

    public String getTable() {
        return table;
    }

    public void setTable(String table) {
        this.table = table;
    }

    public String getColumn() {
        return column;
    }

    public void setColumn(String column) {
        this.column = column;
    }

    public Technique getTechnique() {
        return technique;
    }

    public void setTechnique(Technique technique) {
        this.technique = technique;
    }

    public Source getSource() {
        return source;
    }

    public void setSource(Source source) {
        this.source = source;
    }

    public String getReason() {
        return reason;
    }

    public void setReason(String reason) {
        this.reason = reason;
    }
}
