package pe.edu.upt.enmascarador.model;

/** Roles del sistema (RF002 / RN08). */
public enum RoleEnum {
    ADMIN("Administrador / DBA", "Acceso total: conexiones, mapeo, Dry Run, ejecución definitiva, historial y usuarios."),
    DEVELOPER("Desarrollador / Tester", "Configura el origen, revisa el mapeo y ejecuta simulaciones Dry Run."),
    AUDITOR("Auditor de cumplimiento", "Consulta el historial de ejecuciones, los logs y descarga reportes CSV.");

    private final String label;
    private final String description;

    RoleEnum(String label, String description) {
        this.label = label;
        this.description = description;
    }

    public String getLabel() {
        return label;
    }

    public String getDescription() {
        return description;
    }

    public String getName() {
        return name();
    }
}
