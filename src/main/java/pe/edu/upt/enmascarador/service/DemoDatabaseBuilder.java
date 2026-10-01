package pe.edu.upt.enmascarador.service;

import java.io.IOException;
import java.io.Writer;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import net.datafaker.Faker;
import pe.edu.upt.enmascarador.model.DbEngine;

/**
 * Genera la BD de demostración "FinanTech Data Solutions" (caso de estudio del SRS) con datos ficticios pero
 * realistas: clientes, cuentas, tarjetas, transacciones, empleados, pacientes, atenciones y pedidos.
 *
 * <p>Incluye a propósito: una FK por clave natural (cuentas.cliente_dni → clientes.dni), DNI repetidos entre
 * clientes, empleados y pacientes (para demostrar el determinismo) y columnas UNIQUE.
 * La generación usa una semilla fija, por lo que siempre produce los mismos datos.
 */
public final class DemoDatabaseBuilder {

    private static final String[] STREETS = {"Av. Bolognesi", "Calle Zela", "Av. Leguía", "Jr. Inclán", "Av. San Martín",
        "Calle Arias Aragüez", "Av. Pinto", "Av. Industrial", "Jr. Callao", "Av. Jorge Basadre", "Calle Alto Lima",
        "Av. Patricio Meléndez", "Jr. Hipólito Unanue", "Av. Gregorio Albarracín", "Calle Billinghurst"};
    private static final String[] DISTRICTS = {"Tacna", "Alto de la Alianza", "Ciudad Nueva", "Pocollay",
        "Coronel Gregorio Albarracín Lanchipa", "Calana", "Pachía", "Inclán", "Sama", "La Yarada Los Palos"};
    private static final String[] EMAIL_DOMAINS = {"gmail.com", "hotmail.com", "outlook.com", "yahoo.es", "upt.pe"};
    private static final String[] JOBS = {"Analista de créditos", "Cajero", "Asesor comercial", "Jefe de agencia",
        "Analista de riesgos", "Desarrollador", "Oficial de cumplimiento", "Gestor de cobranzas"};
    private static final String[] DIAGNOSES = {"Hipertensión arterial esencial", "Diabetes mellitus tipo 2",
        "Rinofaringitis aguda", "Gastritis crónica", "Lumbalgia mecánica", "Ansiedad generalizada",
        "Asma bronquial", "Infección urinaria", "Migraña sin aura", "Dermatitis atópica"};
    private static final String[] MERCHANTS = {"Supermercado Plaza Vea", "Farmacia Inkafarma", "Grifo Repsol",
        "Restaurante El Sabor Tacneño", "Tienda Hiraoka", "Pago de servicios EPS Tacna", "Transferencia interbancaria",
        "Retiro en cajero", "Compra en línea", "Pago de luz Electrosur"};

    private final Faker faker;
    private final Random random;

    public DemoDatabaseBuilder() {
        this.random = new Random(2026);
        this.faker = new Faker(Locale.forLanguageTag("es"), random);
    }

    // ------------------------------------------------------------- esquema

    private static final String[][] DDL = {
        {"clientes", "id INTEGER PRIMARY KEY, dni VARCHAR(8) NOT NULL UNIQUE, nombres VARCHAR(60) NOT NULL, "
            + "apellidos VARCHAR(80) NOT NULL, email VARCHAR(120) UNIQUE, telefono VARCHAR(15), direccion VARCHAR(150), "
            + "distrito VARCHAR(60), fecha_nacimiento DATE, fecha_registro DATE"},
        {"cuentas", "id INTEGER PRIMARY KEY, cliente_dni VARCHAR(8) NOT NULL, "
            + "numero_cuenta VARCHAR(20) NOT NULL UNIQUE, tipo VARCHAR(20), moneda VARCHAR(3), saldo DECIMAL(12,2), fecha_apertura DATE, "
            + "FOREIGN KEY (cliente_dni) REFERENCES clientes(dni)"},
        {"tarjetas", "id INTEGER PRIMARY KEY, cuenta_id INTEGER NOT NULL, "
            + "numero_tarjeta VARCHAR(19) NOT NULL UNIQUE, marca VARCHAR(20), fecha_vencimiento VARCHAR(5), limite_credito DECIMAL(12,2), "
            + "FOREIGN KEY (cuenta_id) REFERENCES cuentas(id)"},
        {"transacciones", "id INTEGER PRIMARY KEY, cuenta_id INTEGER NOT NULL, fecha TIMESTAMP, "
            + "descripcion VARCHAR(120), monto DECIMAL(12,2), canal VARCHAR(20), FOREIGN KEY (cuenta_id) REFERENCES cuentas(id)"},
        {"empleados", "id INTEGER PRIMARY KEY, dni VARCHAR(8) NOT NULL UNIQUE, nombre_completo VARCHAR(150) NOT NULL, "
            + "cargo VARCHAR(60), email VARCHAR(120) UNIQUE, celular VARCHAR(15), sueldo DECIMAL(10,2), fecha_ingreso DATE"},
        {"pacientes", "id INTEGER PRIMARY KEY, dni VARCHAR(8) NOT NULL UNIQUE, nombres VARCHAR(60) NOT NULL, "
            + "apellidos VARCHAR(80) NOT NULL, fecha_nacimiento DATE, historia_clinica VARCHAR(12) NOT NULL UNIQUE, "
            + "seguro VARCHAR(16), telefono VARCHAR(15)"},
        {"atenciones", "id INTEGER PRIMARY KEY, paciente_id INTEGER NOT NULL, fecha_atencion DATE, "
            + "especialidad VARCHAR(40), diagnostico VARCHAR(200), medico VARCHAR(120), peso DECIMAL(5,2), "
            + "FOREIGN KEY (paciente_id) REFERENCES pacientes(id)"},
        {"pedidos", "id INTEGER PRIMARY KEY, cliente_id INTEGER NOT NULL, fecha DATE, "
            + "direccion_envio VARCHAR(150), total DECIMAL(10,2), estado VARCHAR(20), FOREIGN KEY (cliente_id) REFERENCES clientes(id)"}
    };

    /** Datos generados: tabla → (columnas, filas). Se usa para SQLite y para exportar scripts SQL. */
    public static final class Dataset {
        public final Map<String, List<String>> columns = new LinkedHashMap<>();
        public final Map<String, List<Object[]>> rows = new LinkedHashMap<>();
    }

    public Dataset generate() {
        Dataset ds = new Dataset();
        Set<String> dnis = new HashSet<>();
        Set<String> emails = new HashSet<>();

        // clientes
        List<Object[]> clientes = new ArrayList<>();
        for (int i = 1; i <= 1000; i++) {
            String nombres = faker.name().firstName() + (random.nextInt(3) == 0 ? " " + faker.name().firstName() : "");
            String apellidos = faker.name().lastName() + " " + faker.name().lastName();
            String dni = uniqueDni(dnis);
            String email = uniqueEmail(emails, nombres, apellidos);
            clientes.add(new Object[] {i, dni, nombres, apellidos, email, phone(), address(),
                DISTRICTS[random.nextInt(DISTRICTS.length)], date(1950, 2005), date(2015, 2026)});
        }
        put(ds, "clientes", clientes, "id", "dni", "nombres", "apellidos", "email", "telefono", "direccion", "distrito",
                "fecha_nacimiento", "fecha_registro");

        // cuentas (FK por clave natural: cliente_dni)
        List<Object[]> cuentas = new ArrayList<>();
        Set<String> accountNumbers = new HashSet<>();
        String[] tipos = {"AHORROS", "CORRIENTE", "CTS", "PLAZO FIJO"};
        for (int i = 1; i <= 1500; i++) {
            Object[] cliente = clientes.get(i <= 1000 ? i - 1 : random.nextInt(1000));
            String numero;
            do {
                numero = "191-" + digits(8) + "-" + random.nextInt(10) + "-" + digits(2);
            } while (!accountNumbers.add(numero));
            cuentas.add(new Object[] {i, cliente[1], numero, tipos[random.nextInt(tipos.length)],
                random.nextInt(4) == 0 ? "USD" : "PEN", money(50, 85000), date(2016, 2026)});
        }
        put(ds, "cuentas", cuentas, "id", "cliente_dni", "numero_cuenta", "tipo", "moneda", "saldo", "fecha_apertura");

        // tarjetas
        List<Object[]> tarjetas = new ArrayList<>();
        Set<String> cards = new HashSet<>();
        for (int i = 1; i <= 1000; i++) {
            boolean visa = random.nextBoolean();
            String card;
            do {
                card = card(visa ? "455788" : "524135");
            } while (!cards.add(card));
            tarjetas.add(new Object[] {i, 1 + random.nextInt(1500), card, visa ? "VISA" : "MASTERCARD",
                String.format("%02d/%02d", 1 + random.nextInt(12), 27 + random.nextInt(5)), money(500, 30000)});
        }
        put(ds, "tarjetas", tarjetas, "id", "cuenta_id", "numero_tarjeta", "marca", "fecha_vencimiento", "limite_credito");

        // transacciones
        List<Object[]> trx = new ArrayList<>();
        String[] canales = {"AGENCIA", "APP", "WEB", "CAJERO", "POS"};
        for (int i = 1; i <= 5000; i++) {
            LocalDateTime ts = LocalDateTime.of(2026, 1, 1, 0, 0).plusMinutes(random.nextInt(60 * 24 * 270));
            trx.add(new Object[] {i, 1 + random.nextInt(1500), ts.format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")),
                MERCHANTS[random.nextInt(MERCHANTS.length)], money(5, 4500), canales[random.nextInt(canales.length)]});
        }
        put(ds, "transacciones", trx, "id", "cuenta_id", "fecha", "descripcion", "monto", "canal");

        // empleados (los 25 primeros también son clientes: mismo DNI)
        List<Object[]> empleados = new ArrayList<>();
        for (int i = 1; i <= 80; i++) {
            String dni;
            String nombre;
            if (i <= 25) {
                Object[] c = clientes.get(i * 7);
                dni = (String) c[1];
                nombre = c[2] + " " + c[3];
            } else {
                dni = uniqueDni(dnis);
                nombre = faker.name().firstName() + " " + faker.name().lastName() + " " + faker.name().lastName();
            }
            String[] parts = nombre.split(" ");
            empleados.add(new Object[] {i, dni, nombre, JOBS[random.nextInt(JOBS.length)],
                uniqueEmail(emails, parts[0], parts[parts.length - 2]).replaceAll("@.*", "@finantech.pe"), phone(),
                money(1300, 14000), date(2012, 2026)});
        }
        put(ds, "empleados", empleados, "id", "dni", "nombre_completo", "cargo", "email", "celular", "sueldo", "fecha_ingreso");

        // pacientes (los 60 primeros también son clientes)
        List<Object[]> pacientes = new ArrayList<>();
        Set<String> historias = new HashSet<>();
        for (int i = 1; i <= 400; i++) {
            String dni;
            String nombres;
            String apellidos;
            Object fnac;
            if (i <= 60) {
                Object[] c = clientes.get(i * 13);
                dni = (String) c[1];
                nombres = (String) c[2];
                apellidos = (String) c[3];
                fnac = c[8];
            } else {
                dni = uniqueDni(dnis);
                nombres = faker.name().firstName();
                apellidos = faker.name().lastName() + " " + faker.name().lastName();
                fnac = date(1940, 2024);
            }
            String hc;
            do {
                hc = "HC-" + digits(8);
            } while (!historias.add(hc));
            pacientes.add(new Object[] {i, dni, nombres, apellidos, fnac, hc,
                random.nextInt(3) == 0 ? null : "SIS-" + digits(10), phone()});
        }
        put(ds, "pacientes", pacientes, "id", "dni", "nombres", "apellidos", "fecha_nacimiento", "historia_clinica", "seguro", "telefono");

        // atenciones
        List<Object[]> atenciones = new ArrayList<>();
        String[] especialidades = {"Medicina general", "Cardiología", "Pediatría", "Endocrinología", "Traumatología", "Psicología"};
        for (int i = 1; i <= 1200; i++) {
            atenciones.add(new Object[] {i, 1 + random.nextInt(400), date(2024, 2026),
                especialidades[random.nextInt(especialidades.length)], DIAGNOSES[random.nextInt(DIAGNOSES.length)],
                "Dr(a). " + faker.name().firstName() + " " + faker.name().lastName(),
                BigDecimal.valueOf(45 + random.nextInt(60) + random.nextInt(100) / 100.0).setScale(2, RoundingMode.HALF_UP)});
        }
        put(ds, "atenciones", atenciones, "id", "paciente_id", "fecha_atencion", "especialidad", "diagnostico", "medico", "peso");

        // pedidos (retail)
        List<Object[]> pedidos = new ArrayList<>();
        String[] estados = {"ENTREGADO", "EN CAMINO", "PENDIENTE", "ANULADO"};
        for (int i = 1; i <= 2000; i++) {
            Object[] c = clientes.get(random.nextInt(1000));
            pedidos.add(new Object[] {i, c[0], date(2025, 2026), random.nextInt(4) == 0 ? address() : c[6],
                money(15, 3800), estados[random.nextInt(estados.length)]});
        }
        put(ds, "pedidos", pedidos, "id", "cliente_id", "fecha", "direccion_envio", "total", "estado");
        return ds;
    }

    private static void put(Dataset ds, String table, List<Object[]> rows, String... columns) {
        ds.columns.put(table, List.of(columns));
        ds.rows.put(table, rows);
    }

    private String uniqueDni(Set<String> used) {
        String dni;
        do {
            dni = String.format("%08d", 1_000_000 + random.nextInt(79_000_000));
        } while (!used.add(dni));
        return dni;
    }

    private String uniqueEmail(Set<String> used, String nombres, String apellidos) {
        String base = FakeDataGeneratorService.slug(nombres.split(" ")[0]) + "." + FakeDataGeneratorService.slug(apellidos.split(" ")[0]);
        String domain = EMAIL_DOMAINS[random.nextInt(EMAIL_DOMAINS.length)];
        String email = base + "@" + domain;
        int n = 1;
        while (!used.add(email)) {
            email = base + (++n) + "@" + domain;
        }
        return email;
    }

    private String phone() {
        return "9" + digits(8);
    }

    private String address() {
        return STREETS[random.nextInt(STREETS.length)] + " " + (100 + random.nextInt(2400));
    }

    private String digits(int n) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < n; i++) {
            sb.append(random.nextInt(10));
        }
        return sb.toString();
    }

    private String card(String bin) {
        String payload = bin + digits(9);
        return payload + FormatPreservingService.luhnCheckDigit(payload);
    }

    private BigDecimal money(int min, int max) {
        return BigDecimal.valueOf(min + random.nextInt(max - min) + random.nextInt(100) / 100.0).setScale(2, RoundingMode.HALF_UP);
    }

    private String date(int fromYear, int toYear) {
        LocalDate start = LocalDate.of(fromYear, 1, 1);
        LocalDate end = toYear >= 2026 ? LocalDate.of(2026, 9, 30) : LocalDate.of(toYear, 12, 31);
        long days = end.toEpochDay() - start.toEpochDay();
        return start.plusDays(random.nextInt((int) days + 1)).toString();
    }

    // ------------------------------------------------------------- SQLite

    /** Crea el archivo SQLite de demostración (si ya existe, lo reemplaza). */
    public static void createSqlite(Path file) throws SQLException, IOException {
        Files.createDirectories(file.toAbsolutePath().getParent());
        Path tmp = file.resolveSibling(file.getFileName() + ".tmp");
        Files.deleteIfExists(tmp);
        Dataset ds = new DemoDatabaseBuilder().generate();
        try {
            Class.forName("org.sqlite.JDBC");
        } catch (ClassNotFoundException e) {
            throw new SQLException("Driver SQLite no disponible", e);
        }
        try (Connection c = DriverManager.getConnection("jdbc:sqlite:" + tmp.toAbsolutePath().toString().replace('\\', '/'))) {
            c.setAutoCommit(false);
            try (Statement st = c.createStatement()) {
                for (String[] t : DDL) {
                    st.executeUpdate("CREATE TABLE " + t[0] + " (" + t[1] + ")");
                }
            }
            for (Map.Entry<String, List<Object[]>> e : ds.rows.entrySet()) {
                List<String> cols = ds.columns.get(e.getKey());
                String sql = "INSERT INTO " + e.getKey() + " (" + String.join(", ", cols) + ") VALUES ("
                        + "?, ".repeat(cols.size() - 1) + "?)";
                try (PreparedStatement ps = c.prepareStatement(sql)) {
                    for (Object[] row : e.getValue()) {
                        for (int i = 0; i < row.length; i++) {
                            ps.setObject(i + 1, row[i] instanceof BigDecimal bd ? bd.doubleValue() : row[i]);
                        }
                        ps.addBatch();
                    }
                    ps.executeBatch();
                }
            }
            c.commit();
        }
        Files.move(tmp, file, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
    }

    // ------------------------------------------------------- scripts SQL

    /** Exporta la BD demo como script SQL para MySQL o PostgreSQL (carpeta docs/sql y docker-compose). */
    public static void writeSqlScript(DbEngine engine, Path file) throws IOException {
        Dataset ds = new DemoDatabaseBuilder().generate();
        try (Writer w = Files.newBufferedWriter(file, StandardCharsets.UTF_8)) {
            w.write("-- BD de demostración FinanTech Data Solutions (datos ficticios generados con Datafaker)\n");
            w.write("-- Proyecto: Enmascarador de Datos en BD - Base de Datos II - UPT\n");
            w.write("-- Motor: " + engine.getLabel() + "\n\n");
            if (engine == DbEngine.MYSQL) {
                w.write("SET NAMES utf8mb4;\n\n");
            }
            for (int i = DDL.length - 1; i >= 0; i--) {
                w.write("DROP TABLE IF EXISTS " + DDL[i][0] + (engine == DbEngine.POSTGRESQL ? " CASCADE" : "") + ";\n");
            }
            w.write("\n");
            for (String[] t : DDL) {
                String cols = t[1];
                if (engine == DbEngine.MYSQL) {
                    cols = cols.replace("TIMESTAMP", "DATETIME");
                }
                w.write("CREATE TABLE " + t[0] + " (" + cols + ")" + (engine == DbEngine.MYSQL ? " ENGINE=InnoDB DEFAULT CHARSET=utf8mb4" : "") + ";\n");
            }
            w.write("\n");
            for (Map.Entry<String, List<Object[]>> e : ds.rows.entrySet()) {
                List<String> cols = ds.columns.get(e.getKey());
                List<Object[]> rows = e.getValue();
                for (int start = 0; start < rows.size(); start += 200) {
                    w.write("INSERT INTO " + e.getKey() + " (" + String.join(", ", cols) + ") VALUES\n");
                    int end = Math.min(rows.size(), start + 200);
                    for (int r = start; r < end; r++) {
                        Object[] row = rows.get(r);
                        StringBuilder sb = new StringBuilder("(");
                        for (int i = 0; i < row.length; i++) {
                            sb.append(i > 0 ? ", " : "").append(literal(row[i]));
                        }
                        sb.append(r == end - 1 ? ");\n" : "),\n");
                        w.write(sb.toString());
                    }
                }
                w.write("\n");
            }
        }
    }

    private static String literal(Object v) {
        if (v == null) {
            return "NULL";
        }
        if (v instanceof Number n) {
            return n instanceof BigDecimal bd ? bd.toPlainString() : n.toString();
        }
        return "'" + v.toString().replace("'", "''") + "'";
    }

    /** Uso: java DemoDatabaseBuilder carpetaSalida  → genera los scripts para MySQL y PostgreSQL. */
    public static void main(String[] args) throws Exception {
        Path out = Path.of(args.length > 0 ? args[0] : "docs/sql");
        Files.createDirectories(out);
        writeSqlScript(DbEngine.MYSQL, out.resolve("finantech_demo_mysql.sql"));
        writeSqlScript(DbEngine.POSTGRESQL, out.resolve("finantech_demo_postgresql.sql"));
        createSqlite(out.resolve("finantech_demo.db"));
        System.out.println("Scripts generados en " + out.toAbsolutePath());
    }
}
