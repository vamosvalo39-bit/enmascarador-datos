# Enmascarador de Datos en BD

Aplicación web que transforma datos sensibles almacenados en bases de datos relacionales (**MySQL, PostgreSQL y SQLite**)
en datos ficticios pero funcionalmente equivalentes, para usarlos en desarrollo, pruebas y capacitación sin exponer
información personal (Ley N.° 29733).

**Curso:** Base de Datos II · Escuela Profesional de Ingeniería de Sistemas · Universidad Privada de Tacna · 2026
**Docente:** Ing. Patrick José Cuadros Quiroga
**Integrantes:**

- Jimenez Laura, Carlos Raí (2023078693): líder del proyecto, analista y arquitecto
- Cutipa Flores, Arturo Sebastian (2023078338): desarrollador full stack y QA

---

## Funcionalidades

| Requerimiento | Implementación |
|---|---|
| RF001 Autenticación | Contraseñas con hash **Argon2** (Password4j), sesión de 30 min, bloqueo tras 5 intentos fallidos |
| RF002 Roles (RN08) | **Administrador** (todo), **Desarrollador** (origen, mapeo y Dry Run), **Auditor** (historial y reportes) |
| RF003 Conexiones JDBC | MySQL (MariaDB Connector/J), PostgreSQL y SQLite. El origen se abre **solo lectura** (RN01) |
| RF004 Subida de SQLite | Hasta 50 MB, valida la cabecera y ejecuta `PRAGMA quick_check`. Se borra al terminar o al cerrar sesión (RN06) |
| RF005 Detección automática | Por nombre de columna, tipo SQL y muestra de valores (correos, tarjetas Luhn, celulares, DNI) |
| RF006 Perfiles | Bancario, Salud y Retail (guardados en la BD interna) |
| RF007 Sustitución | Datafaker con semilla derivada del HMAC: nombres, apellidos, correos, direcciones, empresas, textos |
| RF008 Formato preservado | **FF1 (NIST SP 800-38G, Bouncy Castle)** para DNI, tarjetas (conserva BIN y recalcula **Luhn**) y teléfonos/cuentas |
| RF009 Determinismo | **HMAC-SHA256** con la semilla `MASKING_MASTER_SALT`: mismo valor, mismo resultado en todas las tablas y motores, sin tablas de mapeo |
| RF010 Ofuscación | Fechas ±180 días y números ±15 %, desplazamiento derivado del HMAC |
| RF011 Mezcla | Permutación de valores dentro de la columna (conserva media y desviación). Bloqueada en claves (RN04) |
| RF012 Dry Run | Muestra de 10 a 100 registros por tabla con comparación Antes / Después. No escribe nada (la mezcla se omite, RN07) |
| RF013 Ejecución asíncrona | `ExecutorService`, lectura por bloques, `executeBatch` de 1 000 filas, orden topológico por FK y barra de avance |
| RF014 Logs | Log4j 2 (consola y archivo rotativo) más el log de cada ejecución en la BD interna, sin datos sensibles ni semilla |
| RF015 Reportes CSV | Por ejecución y del historial completo, generados bajo demanda |
| RNF005 Integridad | Al terminar, verifica cada FK en el destino y reporta los **registros huérfanos** (meta: 0) |

Las claves sustitutas (ID autoincrementales) se copian sin cambios (RN03). Si una FK apunta a una clave natural
(p. ej. `cuentas.cliente_dni → clientes.dni`), recibe automáticamente la misma técnica que la columna referenciada.

## Tecnologías

Java 17 · Jakarta EE 10 (Servlets 6, JSP 3.1, JSTL 3) · Apache Tomcat 10.1 · JDBC · Datafaker 2 · Bouncy Castle (FF1) ·
Password4j (Argon2) · Log4j 2 · HikariCP · JUnit 6 · Maven · Docker / Railway. Licencia MIT.

## Estructura

```
src/main/java/pe/edu/upt/enmascarador/
├── config/    AppConfig (variables de entorno)
├── model/     User, RoleEnum, SchemaInfo, TableInfo, ColumnInfo, Rule, Technique, MaskingJobConfig, JobResult…
├── dao/       ConnectionManager, SourceDatabaseReaderDAO, DestinationDatabaseWriterDAO,
│              UserAccountDAO, AuditExecutionLogDAO, MaskingProfileDAO, AppDatabase
├── masking/   ITransformer, SubstitutionMasker, FpeFf1Masker, DeterministicHmacMasker, ShufflingMasker, TransformerFactory
├── service/   MaskingEngine, SchemaInspectorService, DeterministicHashService, FormatPreservingService,
│              FakeDataGeneratorService, JobManager, MaskingProfiles, DemoDatabaseBuilder
└── web/       AuthServlet, ConnectionServlet, SchemaServlet, MaskingJobServlet, ReportServlet, UserServlet,
               DashboardServlet, SecurityFilter (RBAC + CSRF + cabeceras), AppContextListener
src/main/webapp/WEB-INF/views/   LoginView, ConnectionConfigView, SchemaMappingView, DryRunPreviewView,
                                 ExecutionView, JobProgressView, AuditReportView… (JSP)
docs/sql/        BD demo FinanTech para MySQL, PostgreSQL y SQLite
FD01 … FD06      Informes del proyecto en la raíz (FD03 v3.3, FD04 arquitectura, FD05 informe final, FD06 propuesta)
docs/informes/   FD01 y FD02 v3.2, versiones «con cambios» y la revisión de los informes
docs/diagramas/  Diagramas UML en PlantUML (.puml) y sus imágenes (png/)
docs/capturas/   Capturas de pantalla de la aplicación
```

## Ejecución local

Requisitos: **JDK 17 o superior**. No hace falta instalar Maven ni Tomcat: el *Maven Wrapper* descarga Maven y el plugin
Cargo descarga Apache Tomcat 10.1 la primera vez.

```bash
run-local.cmd
```

En Linux o macOS se usa `./run-local.sh`. Luego abra **http://localhost:8080** con alguno de estos usuarios de demostración:

| Usuario | Contraseña | Rol |
|---|---|---|
| `admin` | `Admin#2026` | Administrador / DBA |
| `desarrollador` | `Dev#2026` | Desarrollador / Tester |
| `auditor` | `Audit#2026` | Auditor de cumplimiento |

Flujo de prueba: **Conexión origen → Usar BD demo → Mapeo → Dry Run → Ejecutar → Descargar BD enmascarada / Reporte CSV**.

Los datos locales (BD interna SQLite, BD demo y logs) se guardan en `%USERPROFILE%\enmascarador-data`.

### Con NetBeans

Abra la carpeta como proyecto Maven, registre un servidor **Apache Tomcat 10.1** y ejecute el proyecto (Run).
Defina la variable de entorno `MASKING_MASTER_SALT` antes de abrir NetBeans para que la semilla sea fija.

### Con Docker (incluye MySQL 8.4 y PostgreSQL 16 con la BD demo)

```bash
docker compose up --build
```

| Servicio | Desde la app (red Docker) | Desde su PC (HeidiSQL) | BD origen | BD destino | Usuario |
|---|---|---|---|---|---|
| MySQL | `mysql:3306` | `localhost:3307` | `finantech` (usuario `lector` / `lector2026`, solo SELECT) | `finantech_qa` | `enmascarador` / `enmascarador` |
| PostgreSQL | `postgres:5432` | `localhost:5433` | `finantech` | `finantech_qa` | `enmascarador` / `enmascarador` |

### Pruebas

```bash
mvnw.cmd test
```

Las 23 pruebas cubren lo siguiente: FF1 sin colisiones (20 000 DNI), Luhn, dígito verificador del DNI, determinismo entre
instancias, rango de la ofuscación, mezcla que conserva los valores, detección automática, reglas RN03 y RN04,
propagación por FK, Dry Run y un pipeline completo sobre la BD demo (0 huérfanos y ≥ 10 000 registros por minuto).

## Despliegue en Railway

1. Suba el repositorio a GitHub y cree en Railway un proyecto **Deploy from GitHub repo**. Railway detecta el `Dockerfile`
   y el archivo `railway.json`, que configura el *healthcheck* en `/health`.
2. Agregue un servicio **PostgreSQL** al proyecto. La aplicación usa automáticamente la variable `DATABASE_URL` para su BD interna.
3. En **Variables** del servicio web defina las siguientes:

   | Variable | Valor |
   |---|---|
   | `MASKING_MASTER_SALT` | Cadena aleatoria larga (p. ej. salida de `openssl rand -base64 32`). **No la cambie ni la publique.** |
   | `DATABASE_URL` | `${{Postgres.DATABASE_URL}}` (referencia al servicio PostgreSQL) |
   | `ADMIN_PASSWORD` | Contraseña inicial del usuario `admin` |
   | `SEED_DEMO_USERS` | `true` para la demo (crea `desarrollador` y `auditor`); `false` en un entorno real |

4. Opcional: monte un **Volume** en `/data` para conservar la BD demo y los logs entre despliegues.
5. En **Settings → Networking** genere el dominio público.

### Variables de entorno

| Variable | Descripción | Valor por defecto |
|---|---|---|
| `MASKING_MASTER_SALT` | Semilla secreta del HMAC y de la clave FF1 (RN02). Nunca se guarda en la BD ni en los logs | aleatoria temporal (con advertencia) |
| `APP_DB_URL`, `APP_DB_USER`, `APP_DB_PASSWORD` | BD interna (usuarios, perfiles e historial) | SQLite en `DATA_DIR` |
| `DATABASE_URL` | Alternativa con el formato de Railway (`postgresql://usuario:clave@host:puerto/bd`) | — |
| `DATA_DIR` | Carpeta de datos y logs | `~/enmascarador-data` (`/data` en Docker) |
| `ADMIN_PASSWORD` | Contraseña inicial de `admin` | `Admin#2026` |
| `SEED_DEMO_USERS` | Crea los usuarios de demostración | `true` |
| `MAX_UPLOAD_MB` | Tamaño máximo del archivo SQLite | `50` |

## Seguridad

- El origen se abre en solo lectura y el destino debe ser una BD distinta del origen.
- Las credenciales de conexión viven solo en la sesión (en memoria); no se persisten ni se registran en los logs.
- Se usan consultas parametrizadas y los identificadores se escapan según el motor.
- La salida se escapa en las JSP, los formularios llevan token CSRF y se envían las cabeceras CSP, X-Frame-Options y nosniff.
- La cookie de sesión es HttpOnly y SameSite=Lax, y el identificador de sesión se regenera al iniciar sesión.
- En los reportes CSV se neutralizan las fórmulas.
- **Limitación conocida:** el enmascaramiento determinista conserva la distribución de frecuencias de los valores y, si la
  semilla se filtra, es posible recalcular la correspondencia. Proteja `MASKING_MASTER_SALT`.
