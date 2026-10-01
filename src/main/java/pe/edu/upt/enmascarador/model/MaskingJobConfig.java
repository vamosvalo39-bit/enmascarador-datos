package pe.edu.upt.enmascarador.model;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Configuración completa de un trabajo de enmascaramiento (definitivo o Dry Run). */
public class MaskingJobConfig {

    private ConnectionProfile source;
    private ConnectionProfile destination;
    private SchemaInfo schema;
    private List<String> tables = new ArrayList<>();
    private Map<String, Rule> rules = new LinkedHashMap<>();
    private boolean createTables = true;
    private boolean truncateTables = true;
    private int batchSize = 1000;
    private int dryRunLimit = 100;
    private String username;
    private String profileName;

    public Technique techniqueFor(String table, String column) {
        Rule r = rules.get(Rule.key(table, column));
        return r == null ? Technique.COPY : r.getTechnique();
    }

    public ConnectionProfile getSource() {
        return source;
    }

    public void setSource(ConnectionProfile source) {
        this.source = source;
    }

    public ConnectionProfile getDestination() {
        return destination;
    }

    public void setDestination(ConnectionProfile destination) {
        this.destination = destination;
    }

    public SchemaInfo getSchema() {
        return schema;
    }

    public void setSchema(SchemaInfo schema) {
        this.schema = schema;
    }

    public List<String> getTables() {
        return tables;
    }

    public void setTables(List<String> tables) {
        this.tables = tables;
    }

    public Map<String, Rule> getRules() {
        return rules;
    }

    public void setRules(Map<String, Rule> rules) {
        this.rules = rules;
    }

    public boolean isCreateTables() {
        return createTables;
    }

    public void setCreateTables(boolean createTables) {
        this.createTables = createTables;
    }

    public boolean isTruncateTables() {
        return truncateTables;
    }

    public void setTruncateTables(boolean truncateTables) {
        this.truncateTables = truncateTables;
    }

    public int getBatchSize() {
        return batchSize;
    }

    public void setBatchSize(int batchSize) {
        this.batchSize = batchSize;
    }

    public int getDryRunLimit() {
        return dryRunLimit;
    }

    public void setDryRunLimit(int dryRunLimit) {
        this.dryRunLimit = dryRunLimit;
    }

    public String getUsername() {
        return username;
    }

    public void setUsername(String username) {
        this.username = username;
    }

    public String getProfileName() {
        return profileName;
    }

    public void setProfileName(String profileName) {
        this.profileName = profileName;
    }
}
