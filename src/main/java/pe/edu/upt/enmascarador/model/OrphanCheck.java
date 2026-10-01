package pe.edu.upt.enmascarador.model;

/** Verificación post-carga de una clave foránea en la BD destino (RNF005: 0 % de registros huérfanos). */
public record OrphanCheck(String foreignKey, long orphans) {

    public String getForeignKey() {
        return foreignKey;
    }

    public long getOrphans() {
        return orphans;
    }

    public boolean isOk() {
        return orphans == 0;
    }
}
