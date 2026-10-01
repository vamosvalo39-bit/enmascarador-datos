package pe.edu.upt.enmascarador.service;

import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;
import pe.edu.upt.enmascarador.dao.SourceDatabaseReaderDAO;
import pe.edu.upt.enmascarador.model.ColumnInfo;
import pe.edu.upt.enmascarador.model.DbEngine;
import pe.edu.upt.enmascarador.model.ForeignKeyInfo;
import pe.edu.upt.enmascarador.model.MaskingProfile;
import pe.edu.upt.enmascarador.model.Rule;
import pe.edu.upt.enmascarador.model.SchemaInfo;
import pe.edu.upt.enmascarador.model.TableInfo;
import pe.edu.upt.enmascarador.model.Technique;

/**
 * Inspección del esquema origen (RF005): lee DatabaseMetaData, detecta columnas sensibles por nombre, tipo y
 * muestra de valores, aplica perfiles y valida las reglas de negocio RN03 y RN04.
 */
public class SchemaInspectorService {

    /** Patrón sobre el nombre normalizado → técnica sugerida. El orden importa: gana la primera coincidencia. */
    private record Detection(Pattern pattern, Technique technique, String category) {
    }

    private static final List<Detection> NAME_RULES = List.of(
            d("(^|_)(dni|nro_?doc(umento)?|num(ero)?_?doc(umento)?|doc_?identidad|documento_identidad|cedula|nro_identidad)($|_)",
                    Technique.FPE_DNI, "Documento de identidad"),
            d("tarjeta|(^|_)card(_?num(ber)?)?($|_)|(^|_)pan($|_)|cc_?num", Technique.FPE_CARD, "Tarjeta de pago"),
            d("e_?mail|correo|(^|_)mail($|_)", Technique.SUBST_EMAIL, "Correo electrónico"),
            d("telefono|celular|movil|phone|(^|_)tel($|_)|(^|_)fono($|_)|whatsapp", Technique.FPE_DIGITS, "Teléfono"),
            d("cuenta|account|(^|_)cci($|_)|iban|(^|_)ruc($|_)|historia_?clinica|(^|_)hc($|_)|poliza|pasaporte|passport",
                    Technique.FPE_DIGITS, "Identificador numérico"),
            d("nombre_?completo|full_?name|nombres_y_apellidos|apellidos_y_nombres|titular|beneficiario",
                    Technique.SUBST_FULL_NAME, "Nombre completo"),
            d("razon_social|empresa|company|compania|empleador", Technique.SUBST_COMPANY, "Empresa"),
            d("apellido|last_?name|surname", Technique.SUBST_LAST_NAME, "Apellido"),
            d("(^|_)(nombre|nombres|first_?name|name)($|_)", Technique.SUBST_FIRST_NAME, "Nombre"),
            d("direccion|address|domicilio|(^|_)calle($|_)|residencia", Technique.SUBST_ADDRESS, "Dirección"),
            d("ciudad|(^|_)city($|_)|distrito|localidad", Technique.SUBST_CITY, "Ubicación"),
            d("fecha_?nac|nacimiento|birth|(^|_)dob($|_)|(^|_)f_?nac($|_)", Technique.OBF_DATE, "Fecha de nacimiento"),
            d("sueldo|salario|salary|ingreso|remuneracion|saldo|balance", Technique.SHUFFLE, "Monto / salario"),
            d("monto|importe|amount|limite_credito|deuda", Technique.OBF_NUMBER, "Monto"),
            d("diagnostico|observacion|(^|_)notas?($|_)|comentario|alergia|tratamiento|antecedente",
                    Technique.SUBST_TEXT, "Texto sensible"));

    /** Nombres que contienen "nombre" pero no son de personas. */
    private static final Pattern NOT_PERSON = Pattern.compile(
            "producto|categoria|curso|archivo|tabla|sucursal|banco|marca|plan|servicio|area|cargo|departamento|tipo|usuario_sistema|especialidad|tienda");

    private static final Pattern EMAIL = Pattern.compile("^[\\w.+-]+@[\\w-]+(\\.[\\w-]+)+$");
    private static final Pattern EIGHT_DIGITS = Pattern.compile("^\\d{8}$");
    private static final Pattern PHONE_PE = Pattern.compile("^(\\+?51[\\s-]?)?9\\d{2}[\\s-]?\\d{3}[\\s-]?\\d{3}$");

    private static Detection d(String regex, Technique t, String category) {
        return new Detection(Pattern.compile(regex), t, category);
    }

    // ============================================================ inspección

    /** Lee tablas, columnas, claves primarias, únicas y foráneas, y cuenta registros. */
    public SchemaInfo inspect(Connection conn, DbEngine engine) throws SQLException {
        DatabaseMetaData md = conn.getMetaData();
        SchemaInfo schema = new SchemaInfo(engine, md.getDatabaseProductName() + " " + md.getDatabaseProductVersion());
        String catalog = engine == DbEngine.MYSQL ? conn.getCatalog() : null;
        String schemaName = engine == DbEngine.POSTGRESQL ? conn.getSchema() : null;

        List<String> tableNames = new ArrayList<>();
        try (ResultSet rs = md.getTables(catalog, schemaName, "%", new String[] {"TABLE"})) {
            while (rs.next()) {
                String name = rs.getString("TABLE_NAME");
                if (!name.toLowerCase(Locale.ROOT).startsWith("sqlite_")) {
                    tableNames.add(name);
                }
            }
        }
        tableNames.sort(String.CASE_INSENSITIVE_ORDER);

        for (String tableName : tableNames) {
            TableInfo table = new TableInfo(tableName);
            try (ResultSet rs = md.getColumns(catalog, schemaName, tableName, "%")) {
                while (rs.next()) {
                    ColumnInfo c = new ColumnInfo();
                    c.setName(rs.getString("COLUMN_NAME"));
                    c.setJdbcType(rs.getInt("DATA_TYPE"));
                    c.setTypeName(rs.getString("TYPE_NAME"));
                    c.setSize(rs.getInt("COLUMN_SIZE"));
                    c.setDecimalDigits(rs.getInt("DECIMAL_DIGITS"));
                    c.setNullable(rs.getInt("NULLABLE") != DatabaseMetaData.columnNoNulls);
                    String auto = safeString(rs, "IS_AUTOINCREMENT");
                    c.setAutoIncrement("YES".equalsIgnoreCase(auto));
                    normalizeType(c, engine);
                    table.getColumns().add(c);
                }
            }
            try (ResultSet rs = md.getPrimaryKeys(catalog, schemaName, tableName)) {
                while (rs.next()) {
                    ColumnInfo c = table.getColumn(rs.getString("COLUMN_NAME"));
                    if (c != null) {
                        c.setPrimaryKey(true);
                    }
                }
            }
            if (engine == DbEngine.SQLITE) {
                // En SQLite "INTEGER PRIMARY KEY" es un alias del rowid autoincremental
                List<String> pk = table.getPrimaryKeyColumns();
                if (pk.size() == 1) {
                    ColumnInfo c = table.getColumn(pk.get(0));
                    if ("INTEGER".equalsIgnoreCase(c.getTypeName())) {
                        c.setAutoIncrement(true);
                    }
                }
            }
            readUniqueColumns(md, catalog, schemaName, table);
            try (ResultSet rs = md.getImportedKeys(catalog, schemaName, tableName)) {
                while (rs.next()) {
                    String col = rs.getString("FKCOLUMN_NAME");
                    String refTable = rs.getString("PKTABLE_NAME");
                    String refCol = rs.getString("PKCOLUMN_NAME");
                    ColumnInfo c = table.getColumn(col);
                    if (c != null && refTable != null && refCol != null) {
                        c.setReferencesTable(refTable);
                        c.setReferencesColumn(refCol);
                        table.getForeignKeys().add(new ForeignKeyInfo(tableName, c.getName(), refTable, refCol));
                    }
                }
            }
            schema.getTables().put(tableName, table);
        }

        // Marcar columnas referenciadas por otras tablas y resolver mayúsculas/minúsculas
        for (ForeignKeyInfo fk : schema.getAllForeignKeys()) {
            TableInfo parent = schema.getTable(fk.refTable());
            if (parent != null) {
                ColumnInfo pc = parent.getColumn(fk.refColumn());
                if (pc != null) {
                    pc.setReferencedByOthers(true);
                }
            } else {
                schema.getWarnings().add("La FK " + fk.getLabel() + " apunta a una tabla fuera del esquema.");
            }
        }

        SourceDatabaseReaderDAO reader = new SourceDatabaseReaderDAO(conn, engine);
        for (TableInfo t : schema.getTables().values()) {
            t.setRowCount(reader.countRows(t.getName()));
            if (!t.hasPrimaryKey()) {
                schema.getWarnings().add("La tabla " + t.getName()
                        + " no tiene clave primaria: el proceso puede ser más lento y no se puede verificar la unicidad.");
            }
        }
        return schema;
    }

    private static String safeString(ResultSet rs, String column) {
        try {
            return rs.getString(column);
        } catch (SQLException e) {
            return null;
        }
    }

    private static void readUniqueColumns(DatabaseMetaData md, String catalog, String schemaName, TableInfo table) {
        Map<String, List<String>> indexes = new LinkedHashMap<>();
        try (ResultSet rs = md.getIndexInfo(catalog, schemaName, table.getName(), true, true)) {
            while (rs.next()) {
                if (rs.getBoolean("NON_UNIQUE")) {
                    continue;
                }
                String index = rs.getString("INDEX_NAME");
                String col = rs.getString("COLUMN_NAME");
                if (index != null && col != null) {
                    indexes.computeIfAbsent(index, k -> new ArrayList<>()).add(col);
                }
            }
        } catch (SQLException e) {
            return;
        }
        for (List<String> cols : indexes.values()) {
            if (cols.size() == 1) {
                ColumnInfo c = table.getColumn(cols.get(0));
                if (c != null && !c.isPrimaryKey()) {
                    c.setUnique(true);
                }
            }
        }
    }

    /** SQLite reporta tipos declarados de forma libre: se normalizan a tipos JDBC estándar. */
    private static void normalizeType(ColumnInfo c, DbEngine engine) {
        String t = c.getTypeName() == null ? "" : c.getTypeName().toUpperCase(Locale.ROOT);
        if (engine == DbEngine.SQLITE) {
            if (t.startsWith("DATETIME") || t.startsWith("TIMESTAMP")) {
                c.setJdbcType(Types.TIMESTAMP);
            } else if (t.startsWith("DATE")) {
                c.setJdbcType(Types.DATE);
            } else if (t.startsWith("BOOL")) {
                c.setJdbcType(Types.BOOLEAN);
            } else if (t.startsWith("DECIMAL") || t.startsWith("NUMERIC")) {
                c.setJdbcType(Types.DECIMAL);
                java.util.regex.Matcher m = Pattern.compile("\\((\\d+)\\s*,\\s*(\\d+)\\)").matcher(t);
                if (m.find()) {
                    c.setSize(Integer.parseInt(m.group(1)));
                    c.setDecimalDigits(Integer.parseInt(m.group(2)));
                }
            } else if (t.contains("INT")) {
                c.setJdbcType(t.contains("BIG") ? Types.BIGINT : Types.INTEGER);
            } else if (t.contains("CHAR") || t.contains("TEXT") || t.contains("CLOB") || t.isEmpty()) {
                c.setJdbcType(Types.VARCHAR);
            } else if (t.contains("REAL") || t.contains("FLOA") || t.contains("DOUB")) {
                c.setJdbcType(Types.DOUBLE);
            }
            if (c.getSize() >= 1_000_000_000) {
                c.setSize(0);
            }
        } else if (engine == DbEngine.POSTGRESQL && (t.equals("TEXT") || c.getSize() >= 1_000_000_000)) {
            c.setSize(0);
        }
    }

    // ========================================================== sugerencias

    /** Normaliza nombres: "FechaNacimiento" → "fecha_nacimiento", "Teléfono" → "telefono". */
    public static String normalizeName(String name) {
        String s = name.replaceAll("([a-z0-9])([A-Z])", "$1_$2");
        s = Normalizer.normalize(s, Normalizer.Form.NFD).replaceAll("\\p{M}", "");
        return s.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "_");
    }

    /**
     * Sugiere una técnica para cada columna (detección automática, opcionalmente con un perfil), propaga las
     * técnicas a lo largo de las FK y devuelve las reglas en el orden del esquema.
     *
     * @param reader lector del origen para muestrear valores; puede ser null (solo detección por nombre).
     */
    public Map<String, Rule> suggestRules(SchemaInfo schema, SourceDatabaseReaderDAO reader, MaskingProfile profile) {
        Map<String, Rule> rules = new LinkedHashMap<>();
        for (TableInfo t : schema.getTables().values()) {
            for (ColumnInfo c : t.getColumns()) {
                rules.put(Rule.key(t.getName(), c.getName()), suggest(t, c, reader, profile));
            }
        }
        propagateAlongForeignKeys(schema, rules, new ArrayList<>());
        return rules;
    }

    Rule suggest(TableInfo t, ColumnInfo c, SourceDatabaseReaderDAO reader, MaskingProfile profile) {
        String table = t.getName();
        String col = c.getName();
        if (c.isBinary()) {
            return new Rule(table, col, Technique.COPY, Rule.Source.DEFAULT, "Dato binario: no se enmascara");
        }
        if ((c.isPrimaryKey() || c.isForeignKey()) && c.isIntegral() && !nameLooksLikeIdentityDocument(col)) {
            return new Rule(table, col, Technique.COPY, Rule.Source.DEFAULT, "Clave sustituta: se copia sin cambio (RN03)");
        }
        String norm = normalizeName(col);

        if (profile != null) {
            MaskingProfile.ProfileRule pr = profile.match(norm);
            if (pr != null) {
                Technique tech = adjustForColumn(pr.getTechnique(), c);
                if (tech != null) {
                    return new Rule(table, col, tech, Rule.Source.PROFILE, "Perfil " + profile.getName());
                }
            }
        }

        for (Detection det : NAME_RULES) {
            if (det.pattern().matcher(norm).find()) {
                if (det.technique() == Technique.SUBST_FIRST_NAME && NOT_PERSON.matcher(norm).find()) {
                    continue;
                }
                Technique tech = adjustForColumn(det.technique(), c);
                if (tech != null) {
                    return new Rule(table, col, tech, Rule.Source.AUTO, det.category() + " (por nombre de columna)");
                }
            }
        }

        if (reader != null && c.isText() && !c.isKeyColumn()) {
            Rule byValue = detectByValues(t, c, reader);
            if (byValue != null) {
                return byValue;
            }
        }
        return new Rule(table, col, Technique.COPY, Rule.Source.DEFAULT, "No se detectó información sensible");
    }

    private static boolean nameLooksLikeIdentityDocument(String col) {
        return NAME_RULES.get(0).pattern().matcher(normalizeName(col)).find();
    }

    /** Ajusta la técnica al tipo de la columna; null si no es aplicable. */
    private static Technique adjustForColumn(Technique tech, ColumnInfo c) {
        if (tech == Technique.SHUFFLE && c.isKeyColumn()) {
            return c.isNumeric() ? Technique.OBF_NUMBER : null;
        }
        return isCompatible(tech, c) ? tech : null;
    }

    /** Compatibilidad técnica ↔ tipo de dato de la columna. */
    public static boolean isCompatible(Technique tech, ColumnInfo c) {
        if (c.isBinary()) {
            return tech == Technique.COPY;
        }
        return switch (tech.getFamily()) {
            case NINGUNA, MEZCLA -> true;
            case SUSTITUCION -> c.isText();
            case FORMATO_PRESERVADO -> c.isText() || (c.isNumeric() && c.getDecimalDigits() <= 0);
            case OFUSCACION -> tech == Technique.OBF_DATE ? (c.isTemporal() || c.isText()) : (c.isNumeric() || c.isText());
        };
    }

    private Rule detectByValues(TableInfo t, ColumnInfo c, SourceDatabaseReaderDAO reader) {
        List<String> sample;
        try {
            sample = reader.sampleColumnValues(t.getName(), c.getName(), 50);
        } catch (SQLException e) {
            return null;
        }
        if (sample.size() < 3) {
            return null;
        }
        int email = 0;
        int dni = 0;
        int card = 0;
        int phone = 0;
        for (String v : sample) {
            String s = v.trim();
            if (EMAIL.matcher(s).matches()) {
                email++;
            }
            if (EIGHT_DIGITS.matcher(s).matches()) {
                dni++;
            }
            String digits = s.replaceAll("[\\s-]", "");
            if (digits.matches("\\d{13,19}") && FormatPreservingService.isValidLuhn(digits)) {
                card++;
            }
            if (PHONE_PE.matcher(s).matches()) {
                phone++;
            }
        }
        double n = sample.size();
        if (email / n >= 0.8) {
            return new Rule(t.getName(), c.getName(), Technique.SUBST_EMAIL, Rule.Source.AUTO, "Los valores tienen formato de correo");
        }
        if (card / n >= 0.8) {
            return new Rule(t.getName(), c.getName(), Technique.FPE_CARD, Rule.Source.AUTO, "Los valores son tarjetas válidas (Luhn)");
        }
        if (phone / n >= 0.8) {
            return new Rule(t.getName(), c.getName(), Technique.FPE_DIGITS, Rule.Source.AUTO, "Los valores tienen formato de celular");
        }
        if (dni / n >= 0.8) {
            return new Rule(t.getName(), c.getName(), Technique.FPE_DNI, Rule.Source.AUTO, "Los valores tienen 8 dígitos (posible DNI)");
        }
        return null;
    }

    // =========================================================== validación

    /** Resultado de validar la matriz de reglas. Los errores bloquean la ejecución. */
    public static class ValidationResult {
        private final List<String> errors = new ArrayList<>();
        private final List<String> warnings = new ArrayList<>();
        private final List<String> infos = new ArrayList<>();

        public List<String> getErrors() {
            return errors;
        }

        public List<String> getWarnings() {
            return warnings;
        }

        public List<String> getInfos() {
            return infos;
        }

        public boolean isValid() {
            return errors.isEmpty();
        }
    }

    /**
     * Valida y corrige la matriz de reglas: propaga técnicas por FK, aplica RN03/RN04 y la compatibilidad de tipos.
     */
    public ValidationResult validate(SchemaInfo schema, Map<String, Rule> rules) {
        ValidationResult result = new ValidationResult();
        propagateAlongForeignKeys(schema, rules, result.infos);
        for (TableInfo t : schema.getTables().values()) {
            for (ColumnInfo c : t.getColumns()) {
                Rule r = rules.get(Rule.key(t.getName(), c.getName()));
                if (r == null || r.getTechnique() == Technique.COPY) {
                    continue;
                }
                Technique tech = r.getTechnique();
                String where = t.getName() + "." + c.getName();
                if (!isCompatible(tech, c)) {
                    result.errors.add(where + ": la técnica «" + tech.getFullLabel() + "» no es compatible con el tipo "
                            + c.getTypeLabel() + ".");
                    continue;
                }
                if (tech == Technique.SHUFFLE && c.isKeyColumn()) {
                    result.errors.add(where + ": RN04 - la mezcla no se puede aplicar a columnas PRIMARY KEY, UNIQUE o FOREIGN KEY.");
                }
                if (c.isAutoIncrement() || ((c.isPrimaryKey() || c.isForeignKey()) && c.isIntegral()
                        && tech.getFamily() != Technique.Family.FORMATO_PRESERVADO)) {
                    result.errors.add(where + ": RN03 - las claves sustitutas (ID) se copian sin cambio.");
                } else if ((c.isPrimaryKey() || c.isForeignKey()) && c.isIntegral()) {
                    result.warnings.add(where + ": se enmascara una clave numérica; úselo solo si es una clave natural (p. ej. DNI).");
                }
                if (c.isUnique() || (c.isPrimaryKey() && !c.isIntegral())) {
                    boolean bijective = tech.getFamily() == Technique.Family.FORMATO_PRESERVADO || tech == Technique.SUBST_EMAIL;
                    if (!bijective) {
                        result.warnings.add(where + ": la columna es UNIQUE y la técnica «" + tech.getFullLabel()
                                + "» puede generar valores repetidos. Se recomienda formato preservado.");
                    }
                }
            }
        }
        return result;
    }

    /**
     * Integridad referencial (RF009): una FK debe usar la misma técnica que la columna que referencia, para que
     * el mismo valor original se transforme igual en ambas tablas. La técnica del padre se copia al hijo.
     */
    void propagateAlongForeignKeys(SchemaInfo schema, Map<String, Rule> rules, List<String> messages) {
        // Se repite para cubrir cadenas de FK (A → B → C)
        for (int pass = 0; pass < 5; pass++) {
            boolean changed = false;
            for (ForeignKeyInfo fk : schema.getAllForeignKeys()) {
                TableInfo parentTable = schema.getTable(fk.refTable());
                if (parentTable == null) {
                    continue;
                }
                ColumnInfo parentCol = parentTable.getColumn(fk.refColumn());
                if (parentCol == null) {
                    continue;
                }
                Rule parent = rules.get(Rule.key(parentTable.getName(), parentCol.getName()));
                Rule child = rules.get(Rule.key(fk.table(), fk.column()));
                if (parent == null || child == null || parent.getTechnique() == child.getTechnique()) {
                    continue;
                }
                child.setTechnique(parent.getTechnique());
                child.setSource(Rule.Source.PROPAGATED);
                child.setReason("Misma técnica que " + parentTable.getName() + "." + parentCol.getName());
                messages.add(fk.table() + "." + fk.column() + " ahora usa «" + parent.getTechnique().getFullLabel()
                        + "» igual que " + parentTable.getName() + "." + parentCol.getName() + " (integridad referencial).");
                changed = true;
            }
            if (!changed) {
                break;
            }
        }
    }

    /** Orden topológico de las tablas según sus FK (padres primero). Las tablas en ciclos van al final. */
    public static List<String> topologicalOrder(SchemaInfo schema, List<String> tables) {
        Map<String, List<String>> parents = new HashMap<>();
        for (String t : tables) {
            parents.put(t, new ArrayList<>());
        }
        for (ForeignKeyInfo fk : schema.getAllForeignKeys()) {
            TableInfo parent = schema.getTable(fk.refTable());
            if (parent != null && parents.containsKey(fk.table()) && parents.containsKey(parent.getName())
                    && !fk.table().equals(parent.getName())) {
                parents.get(fk.table()).add(parent.getName());
            }
        }
        List<String> ordered = new ArrayList<>();
        List<String> pending = new ArrayList<>(tables);
        boolean progress = true;
        while (!pending.isEmpty() && progress) {
            progress = false;
            for (String t : new ArrayList<>(pending)) {
                if (ordered.containsAll(parents.get(t))) {
                    ordered.add(t);
                    pending.remove(t);
                    progress = true;
                }
            }
        }
        ordered.addAll(pending);
        return ordered;
    }
}
