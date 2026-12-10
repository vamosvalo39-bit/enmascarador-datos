# Enmascarador de Datos en BD

[![Infraestructura](https://github.com/UPT-FAING-EPIS/si783-2026-ii-si783-2026-ii-proyecto-group-9/actions/workflows/infra.yml/badge.svg)](https://github.com/UPT-FAING-EPIS/si783-2026-ii-si783-2026-ii-proyecto-group-9/actions/workflows/infra.yml) [![Liquibase](https://github.com/UPT-FAING-EPIS/si783-2026-ii-si783-2026-ii-proyecto-group-9/actions/workflows/liquibase.yml/badge.svg)](https://github.com/UPT-FAING-EPIS/si783-2026-ii-si783-2026-ii-proyecto-group-9/actions/workflows/liquibase.yml) [![Backup](https://github.com/UPT-FAING-EPIS/si783-2026-ii-si783-2026-ii-proyecto-group-9/actions/workflows/backup.yml/badge.svg)](https://github.com/UPT-FAING-EPIS/si783-2026-ii-si783-2026-ii-proyecto-group-9/actions/workflows/backup.yml) [![Release](https://github.com/UPT-FAING-EPIS/si783-2026-ii-si783-2026-ii-proyecto-group-9/actions/workflows/release.yml/badge.svg)](https://github.com/UPT-FAING-EPIS/si783-2026-ii-si783-2026-ii-proyecto-group-9/actions/workflows/release.yml) [![Documentación](https://github.com/UPT-FAING-EPIS/si783-2026-ii-si783-2026-ii-proyecto-group-9/actions/workflows/docs.yml/badge.svg)](https://github.com/UPT-FAING-EPIS/si783-2026-ii-si783-2026-ii-proyecto-group-9/actions/workflows/docs.yml) [![Pages](https://github.com/UPT-FAING-EPIS/si783-2026-ii-si783-2026-ii-proyecto-group-9/actions/workflows/pages.yml/badge.svg)](https://github.com/UPT-FAING-EPIS/si783-2026-ii-si783-2026-ii-proyecto-group-9/actions/workflows/pages.yml) [![Extensión VS Code](https://github.com/UPT-FAING-EPIS/si783-2026-ii-si783-2026-ii-proyecto-group-9/actions/workflows/vscode-extension.yml/badge.svg)](https://github.com/UPT-FAING-EPIS/si783-2026-ii-si783-2026-ii-proyecto-group-9/actions/workflows/vscode-extension.yml)

Aplicación web que transforma datos sensibles almacenados en bases de datos relacionales (**MySQL, PostgreSQL y SQLite**)
en datos ficticios pero funcionalmente equivalentes, para usarlos en desarrollo, pruebas y capacitación sin exponer
información personal (Ley N.° 29733).

**Curso:** Base de Datos II · Escuela Profesional de Ingeniería de Sistemas · Universidad Privada de Tacna · 2026
**Docente:** Ing. Patrick José Cuadros Quiroga
**Integrantes:**

- Jimenez Laura, Carlos Raí (2023078693): líder del proyecto, analista y arquitecto
- Cutipa Flores, Arturo Sebastian (2023078338): desarrollador full stack y QA

---

## Marco metodológico

| Nivel | Elección del proyecto |
|-------|-----------------------|
| **Tipo** | Enmascaramiento **estático**: genera una copia en la que el dato real ya no existe (el dinámico, como SQL Server DDM, solo lo oculta al consultar) |
| **Metodología** | **DAMA-DMBOK 2** (DAMA International, 2017): Gobierno de datos → Seguridad de datos (cap. 7) |
| **Marco normativo** | **GDPR** (Reglamento UE 2016/679, arts. 25 y 32) y **Ley N.° 29733** (art. 28.4; reglamento D.S. 016-2024-JUS) |

Técnicas: sustitución, mezcla, variación de fechas y montos, cifrado FF1 (NIST SP 800-38G) y claves deterministas
HMAC-SHA256 (RFC 2104). Documento completo con fuentes:
[docs/MARCO_METODOLOGICO.docx](docs/MARCO_METODOLOGICO.docx).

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
| Dashboard de utilización | Menú **Utilización** (`/uso`): indicadores, ejecuciones por día, técnicas, motores, usuarios, tablas y telemetría (7 / 30 / 90 días) |
| API REST v1 | `/api/v1/*` con **tokens personales** (`Authorization: Bearer enm_…`, guardados como SHA-256) que respetan el rol del usuario |
| Integraciones | **Extensión de VS Code**, **CLI**, **agente de GitHub Copilot** y **skill + agente de Claude Code** ([docs/INTEGRACIONES.md](docs/INTEGRACIONES.md)) |

Las claves sustitutas (ID autoincrementales) se copian sin cambios (RN03). Si una FK apunta a una clave natural
(p. ej. `cuentas.cliente_dni → clientes.dni`), recibe automáticamente la misma técnica que la columna referenciada.

## Requisitos no funcionales

| Requisito | Implementación |
|---|---|
| **Sesiones** | Cookie HttpOnly y SameSite=Lax, expiración tras 30 min de inactividad, identificador regenerado al iniciar sesión, bloqueo 5 min tras 5 intentos fallidos |
| **Historiales** | Cada ejecución y Dry Run queda en la BD interna (`ejecucion`, `ejecucion_detalle`, `ejecucion_log`) con filtros, detalle y reportes CSV |
| **Caché** | `TtlCache` en memoria con TTL y tamaño máximo: estadísticas de utilización (30 s, se invalida al guardar una ejecución) y perfiles (5 min). Aciertos y fallos visibles en el dashboard |
| **Logs** | Log4j 2 en consola y archivo rotativo, más el log de cada ejecución en la BD; nunca contraseñas, tokens, credenciales ni la semilla |
| **Telemetría** | `TelemetryService`: peticiones HTTP y de la API por estado, latencia media y p95, inicios de sesión, trabajos, filas enmascaradas, memoria e hilos de la JVM y cachés. Se ve en el dashboard y en **`/metrics`** (formato Prometheus) |

## Tecnologías

Java 17 · Jakarta EE 10 (Servlets 6, JSP 3.1, JSTL 3) · Apache Tomcat 10.1 · JDBC · Datafaker 2 · Bouncy Castle (FF1) ·
Password4j (Argon2) · Log4j 2 · HikariCP · JUnit 6 · Maven · Docker / Railway. Licencia MIT.

## Estructura

```
src/main/java/pe/edu/upt/enmascarador/
├── config/    AppConfig (variables de entorno)
├── model/     User, RoleEnum, SchemaInfo, TableInfo, ColumnInfo, Rule, Technique, MaskingJobConfig, JobResult…
├── dao/       ConnectionManager, SourceDatabaseReaderDAO, DestinationDatabaseWriterDAO, UserAccountDAO,
│              AuditExecutionLogDAO, MaskingProfileDAO, UsageStatsDAO, ApiTokenDAO, AppDatabase
├── masking/   ITransformer, SubstitutionMasker, FpeFf1Masker, DeterministicHmacMasker, ShufflingMasker, TransformerFactory
├── service/   MaskingEngine, SchemaInspectorService, DeterministicHashService, FormatPreservingService,
│              FakeDataGeneratorService, JobManager, MaskingProfiles, DemoDatabaseBuilder, UsageService
├── support/   TtlCache (caché con TTL), TelemetryService (telemetría y /metrics)
└── web/       AuthServlet, ConnectionServlet, SchemaServlet, MaskingJobServlet, ReportServlet, UserServlet,
               DashboardServlet, UsageServlet (/uso, /metrics), ApiServlet (/api/v1), SecurityFilter, AppContextListener
src/main/webapp/WEB-INF/views/   LoginView, ConnectionConfigView, SchemaMappingView, DryRunPreviewView,
                                 ExecutionView, JobProgressView, AuditReportView… (JSP)
docs/sql/        BD demo FinanTech para MySQL, PostgreSQL y SQLite
integraciones/   vscode-enmascarador/ (extensión de VS Code) y cli/ (CLI para terminal y agentes)
.claude/         skills/enmascarador (skill) y agents/enmascarador-dba.md (agente) de Claude Code
config/          checkstyle.xml (estándar de programación verificado en cada build)
docs/            MANUAL_USUARIO.md, INTEGRACIONES.md, ESTANDAR_PROGRAMACION.md, MARCO_METODOLOGICO.docx y benchmark/
infra/           Terraform (Railway: servicio web + PostgreSQL 16), pruebas (tests/*.tftest.hcl) y costos.json
liquibase/       Changelog de la BD interna: tablas, índices, restricciones, comentarios y vistas de uso
scripts/         backup/ (backup.sh, restore.sh), docs/ (generador del README), costos/, ci/ (estado de Terraform)
.github/workflows/  Automatizaciones de CI/CD (ver «Automatización con GitHub Actions»)
FD01 … FD06      Informes del proyecto en la raíz (FD01 factibilidad y FD02 visión en .docx y .md, FD03 v3.3,
                 FD04 arquitectura, FD05 informe final, FD06 propuesta)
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

Las 31 pruebas JUnit cubren lo siguiente: FF1 sin colisiones (20 000 DNI), Luhn, dígito verificador del DNI,
determinismo entre instancias, rango de la ofuscación, mezcla que conserva los valores, detección automática, reglas RN03
y RN04, propagación por FK, Dry Run, un pipeline completo sobre la BD demo (0 huérfanos y ≥ 10 000 registros por minuto),
el benchmark, la caché y la telemetría, las estadísticas del dashboard y los tokens de la API. Además, la extensión de
VS Code tiene 7 pruebas (`npm test`) y una prueba de integración dentro de VS Code.

`mvnw.cmd verify` también ejecuta **Checkstyle** con el [estándar de programación](docs/ESTANDAR_PROGRAMACION.md).

## Integraciones (VS Code, CLI y agente de IA)

| Integración | Qué permite | Código |
|---|---|---|
| **Extensión de VS Code** | Clic derecho sobre un `.db`: detectar columnas sensibles, Dry Run y enmascarar; historial en la barra lateral y dashboard dentro del editor | [`integraciones/vscode-enmascarador`](integraciones/vscode-enmascarador) |
| **Agente de GitHub Copilot** | El mismo agente en el chat de Copilot de VS Code y el prompt `/enmascarar` | [`.github/agents`](.github/agents/enmascarador-dba.agent.md), [`.github/prompts`](.github/prompts/enmascarar.prompt.md) |
| **Skill y agente de Claude Code** | Un agente «DBA de privacidad» que detecta, simula, enmascara y verifica 0 huérfanos con confirmación del usuario | [`.claude/skills/enmascarador`](.claude/skills/enmascarador/SKILL.md), [`.claude/agents`](.claude/agents/enmascarador-dba.md) |
| **CLI** | `node integraciones/cli/enmascarador.js analizar\|dryrun\|enmascarar\|historial\|uso …` | [`integraciones/cli`](integraciones/cli/enmascarador.js) |
| **API REST v1** | Base de las tres anteriores; documentada en [docs/INTEGRACIONES.md](docs/INTEGRACIONES.md) | [`ApiServlet`](src/main/java/pe/edu/upt/enmascarador/web/ApiServlet.java) |

El `.vsix` de la extensión y la CLI se adjuntan a cada **GitHub Release**. Manual de uso de la aplicación:
[docs/MANUAL_USUARIO.md](docs/MANUAL_USUARIO.md).

## Benchmark frente a productos similares

Probamos sobre la misma BD FinanTech **SQL Server Dynamic Data Masking** (Microsoft) y **PostgreSQL Anonymizer**
(Dalibo). Resultados y scripts reproducibles en [`docs/benchmark`](docs/benchmark/README.md):

| | SQL Server DDM | PostgreSQL Anonymizer | **Enmascarador** |
|---|---|---|---|
| Dato real fuera de la copia | ❌ Sigue en la BD (DNI reconstruido en 44 consultas) | ✅ | ✅ |
| Columnas sensibles detectadas automáticamente | 0 | 2 (solo `email`) | **28** |
| Cuentas huérfanas tras enmascarar | — | 1 500 / 1 500 (hubo que quitar la FK) | **0** |
| Tarjetas con Luhn válido y BIN conservado | No (`XXXXXX`) | ≈ 57 % Luhn · 0 % BIN | **100 % · 100 %** |
| Datos falsos en español | — | No soportado | **Sí** |
| Motores | SQL Server | PostgreSQL | **MySQL, PostgreSQL, SQLite** |

## Automatización con GitHub Actions

La aplicación se despliega en **Railway**. Toda la infraestructura (proyecto, servicio web, PostgreSQL 16 con volumen,
dominio público y proxy TCP) se crea con **Terraform** y se despliega con **GitHub Actions**:

| Workflow | Qué hace | Reporte |
|---|---|---|
| [`infra.yml`](.github/workflows/infra.yml) | Terraform en Railway: `fmt`, `validate`, TFLint y **`terraform test` (9 casos)**; `plan` en cada push y `apply` / `destroy` manual. El estado se guarda cifrado en la rama `tfstate` | Pruebas superadas (JUnit) y **costos mensuales con los precios de Railway** |
| [`liquibase.yml`](.github/workflows/liquibase.yml) | Crea los objetos de la BD interna con Liquibase: `validate`, `update`, prueba de `rollback`, `history`, `db-doc`; luego aplica en el PostgreSQL de Railway | Changesets ejecutados y documentación de la BD |
| [`backup.yml`](.github/workflows/backup.yml) | Backup diario con `pg_dump` del PostgreSQL de Railway (rotación GFS: 7 / 35 / 90 días), cifrado opcional y **restauración verificada** | Tamaño, SHA-256 y filas por tabla restauradas |
| [`release.yml`](.github/workflows/release.yml) | Maven `verify` (31 pruebas + Checkstyle), **GitHub Release** con el WAR, la extensión `.vsix` y la CLI, imagen en GHCR y **despliegue en Railway** (`railway up`) con verificación de `/health` | Pruebas JUnit y URL desplegada |
| [`docs.yml`](.github/workflows/docs.yml) | Genera en este README el diccionario de datos, el diagrama ER, los diagramas de clases, componentes y despliegue | Commit automático del README |
| [`pages.yml`](.github/workflows/pages.yml) | Publica el Javadoc (clases, métodos y propiedades) en **GitHub Pages** | Sitio de documentación técnica |
| [`vscode-extension.yml`](.github/workflows/vscode-extension.yml) | Pruebas de la extensión, prueba de integración dentro de VS Code, validación de la CLI y del skill, y empaquetado `.vsix` | Pruebas superadas y `.vsix` |

Cada reporte aparece en el resumen de la ejecución (pestaña **Actions**) y como artifact descargable. Sin secretos, los
workflows ejecutan igualmente sus pruebas y reportes (backup en modo demo) y omiten solo los pasos en Railway.

### Configuración (una sola vez)

1. En Railway cree un token en **Account Settings → Tokens** (token de cuenta o de workspace, no de proyecto).
2. En GitHub (**Settings → Secrets and variables → Actions**) defina los secretos:

   | Secreto | Valor |
   |---|---|
   | `RAILWAY_TOKEN` | El token del paso 1 |
   | `TF_STATE_PASSPHRASE` | Clave larga para cifrar el estado de Terraform |
   | `DB_ADMIN_USER` / `DB_ADMIN_PASSWORD` | Usuario y contraseña (≥ 12 caracteres) del PostgreSQL de Railway |
   | `MASKING_MASTER_SALT` | Semilla secreta (≥ 16 caracteres), p. ej. `openssl rand -base64 32`. **No la cambie ni la publique** |
   | `ADMIN_PASSWORD` | Contraseña inicial del usuario `admin` |
   | `BACKUP_ENCRYPTION_KEY` | Opcional: cifra los backups con GPG |

3. En **Settings → Pages** elija como origen **GitHub Actions**.
4. Ejecute en orden: **Infraestructura (Terraform)** con `apply` → **Base de datos (Liquibase)** → **Release y despliegue**.
   La app queda en `https://enmascarador-g9.up.railway.app` (el subdominio se cambia con la variable `subdominio`).
   Para no consumir crédito, al terminar ejecute **Infraestructura** con `destroy`.

### Costos

Infracost no soporta Railway, así que [`scripts/costos/railway_costos.py`](scripts/costos/railway_costos.py) calcula
el costo mensual con los recursos de `infra/main.tf`, los precios de lista de Railway y el consumo estimado de
[`infra/costos.json`](infra/costos.json). Con los valores actuales, el plan Hobby cuesta unos **USD 8,65 al mes**.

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

<!-- DOCS-AUTO:INICIO -->

## Documentación técnica (generada automáticamente)

> Generada por el workflow `docs.yml` el 2026-11-15 02:41 UTC. No edite esta sección a mano.

### Diccionario de datos

BD interna `enmascarador_app` (PostgreSQL 16), creada por Liquibase (`liquibase/changelog`).

| Tabla | Descripción | Columnas |
|---|---|---|
| [`api_token`](#tabla-api_token) | Tokens de acceso personales para la API REST (extensión de VS Code, CLI y agentes); solo se guarda el hash | 7 |
| [`ejecucion`](#tabla-ejecucion) | Historial de ejecuciones (Dry Run y definitivas) para auditoría (RF014, RF015) | 18 |
| [`ejecucion_detalle`](#tabla-ejecucion_detalle) | Resultado por tabla de cada ejecución | 7 |
| [`ejecucion_log`](#tabla-ejecucion_log) | Líneas del log de una ejecución; nunca contiene datos sensibles ni la semilla | 3 |
| [`perfil`](#tabla-perfil) | Perfiles de enmascaramiento predefinidos: Bancario, Salud y Retail (RF006) | 4 |
| [`perfil_regla`](#tabla-perfil_regla) | Reglas de un perfil: qué técnica aplicar a las columnas que coinciden con un patrón | 5 |
| [`usuario`](#tabla-usuario) | Usuarios de la aplicación con su rol (RF001, RF002) | 8 |

#### Tabla `api_token`

Tokens de acceso personales para la API REST (extensión de VS Code, CLI y agentes); solo se guarda el hash

| Columna | Tipo | Nulo | Clave | Por defecto | Descripción |
|---|---|---|---|---|---|
| `id` | integer | No | PK | autoincremental | Identificador del token |
| `usuario` | character varying(50) | No |  |  | Username dueño del token; la API actúa con su rol |
| `nombre` | character varying(80) | No |  |  | Nombre descriptivo (p. ej. «VS Code laptop») |
| `prefijo` | character varying(12) | No |  |  | Primeros caracteres del token para reconocerlo sin revelarlo |
| `token_hash` | character varying(64) | No | UQ |  | SHA-256 del token; el token en claro solo se muestra una vez al crearlo |
| `creado_en` | character varying(19) | No |  |  | Fecha y hora de creación |
| `ultimo_uso` | character varying(19) | Sí |  |  | Fecha y hora del último uso en la API |

Índices: `api_token_pkey (id)`; `api_token_token_hash_key (token_hash)`; `idx_api_token_usuario (usuario)`

#### Tabla `ejecucion`

Historial de ejecuciones (Dry Run y definitivas) para auditoría (RF014, RF015)

| Columna | Tipo | Nulo | Clave | Por defecto | Descripción |
|---|---|---|---|---|---|
| `id` | integer | No | PK | autoincremental | Identificador de la ejecución |
| `usuario` | character varying(50) | No |  |  | Username de quien lanzó la ejecución |
| `modo` | character varying(20) | No |  |  | DRY_RUN (simulación) o EJECUCION (definitiva) |
| `estado` | character varying(20) | No |  |  | Estado final: COMPLETADO, ERROR, CANCELADO, etc. |
| `motor_origen` | character varying(20) | Sí |  |  | Motor de la BD origen (MySQL, PostgreSQL, SQLite) |
| `origen` | character varying(300) | Sí |  |  | Descripción de la BD origen sin credenciales |
| `motor_destino` | character varying(20) | Sí |  |  | Motor de la BD destino |
| `destino` | character varying(300) | Sí |  |  | Descripción de la BD destino sin credenciales |
| `perfil` | character varying(80) | Sí |  |  | Perfil de enmascaramiento usado |
| `tablas` | integer | No |  | 0 | Número de tablas procesadas |
| `filas` | bigint | No |  | 0 | Número de filas procesadas |
| `columnas_enmascaradas` | integer | No |  | 0 | Número de columnas enmascaradas |
| `huerfanos` | bigint | No |  | 0 | Registros huérfanos encontrados al verificar las FK en el destino (meta: 0, RNF005) |
| `duracion_ms` | bigint | No |  | 0 | Duración total en milisegundos |
| `filas_por_minuto` | bigint | No |  | 0 | Rendimiento: filas procesadas por minuto |
| `inicio` | character varying(19) | No |  |  | Fecha y hora de inicio (yyyy-MM-dd HH:mm:ss) |
| `fin` | character varying(19) | Sí |  |  | Fecha y hora de fin |
| `mensaje` | character varying(1000) | Sí |  |  | Mensaje de error o resumen |

Restricciones: `CHECK (((modo)::text = ANY ((ARRAY['DRY_RUN'::character varying, 'EJECUCION'::character varying])::text[])))`

Índices: `ejecucion_pkey (id)`; `idx_ejecucion_inicio (inicio)`; `idx_ejecucion_modo_estado (modo, estado)`; `idx_ejecucion_usuario (usuario)`

#### Tabla `ejecucion_detalle`

Resultado por tabla de cada ejecución

| Columna | Tipo | Nulo | Clave | Por defecto | Descripción |
|---|---|---|---|---|---|
| `id` | integer | No | PK | autoincremental | Identificador del detalle |
| `ejecucion_id` | integer | No | FK → `ejecucion.id` |  | Ejecución a la que pertenece (FK a ejecucion.id) |
| `tabla` | character varying(128) | No |  |  | Nombre de la tabla procesada |
| `filas` | bigint | No |  | 0 | Filas procesadas en la tabla |
| `columnas` | text | Sí |  |  | Columnas enmascaradas y técnica aplicada |
| `estado` | character varying(30) | No |  |  | Estado de la tabla (OK, ERROR, OMITIDA) |
| `duracion_ms` | bigint | No |  | 0 | Duración en milisegundos |

Índices: `ejecucion_detalle_pkey (id)`; `idx_ejecucion_detalle_ejecucion (ejecucion_id)`

#### Tabla `ejecucion_log`

Líneas del log de una ejecución; nunca contiene datos sensibles ni la semilla

| Columna | Tipo | Nulo | Clave | Por defecto | Descripción |
|---|---|---|---|---|---|
| `id` | integer | No | PK | autoincremental | Identificador de la línea |
| `ejecucion_id` | integer | No | FK → `ejecucion.id` |  | Ejecución a la que pertenece (FK a ejecucion.id) |
| `linea` | character varying(1000) | No |  |  | Texto de la línea del log |

Índices: `ejecucion_log_pkey (id)`; `idx_ejecucion_log_ejecucion (ejecucion_id)`

#### Tabla `perfil`

Perfiles de enmascaramiento predefinidos: Bancario, Salud y Retail (RF006)

| Columna | Tipo | Nulo | Clave | Por defecto | Descripción |
|---|---|---|---|---|---|
| `id` | integer | No | PK | autoincremental | Identificador del perfil |
| `codigo` | character varying(30) | No | UQ |  | Código único del perfil (BANCARIO, SALUD, RETAIL) |
| `nombre` | character varying(80) | No |  |  | Nombre visible del perfil |
| `descripcion` | character varying(400) | Sí |  |  | Descripción del rubro al que aplica |

Índices: `perfil_codigo_key (codigo)`; `perfil_pkey (id)`

#### Tabla `perfil_regla`

Reglas de un perfil: qué técnica aplicar a las columnas que coinciden con un patrón

| Columna | Tipo | Nulo | Clave | Por defecto | Descripción |
|---|---|---|---|---|---|
| `id` | integer | No | PK | autoincremental | Identificador de la regla |
| `perfil_id` | integer | No | FK → `perfil.id` |  | Perfil al que pertenece (FK a perfil.id) |
| `patron` | character varying(300) | No |  |  | Expresión regular sobre el nombre de la columna |
| `tecnica` | character varying(30) | No |  |  | Técnica de enmascaramiento (enum Technique) |
| `prioridad` | integer | No |  |  | Orden de evaluación: menor número, mayor prioridad |

Índices: `idx_perfil_regla_perfil (perfil_id, prioridad)`; `perfil_regla_pkey (id)`

#### Tabla `usuario`

Usuarios de la aplicación con su rol (RF001, RF002)

| Columna | Tipo | Nulo | Clave | Por defecto | Descripción |
|---|---|---|---|---|---|
| `id` | integer | No | PK | autoincremental | Identificador del usuario |
| `username` | character varying(50) | No | UQ |  | Nombre de inicio de sesión, único |
| `nombre_completo` | character varying(120) | No |  |  | Nombre completo del usuario |
| `password_hash` | character varying(255) | No |  |  | Hash Argon2 de la contraseña (Password4j); nunca la contraseña en claro |
| `rol` | character varying(20) | No |  |  | Rol RBAC: ADMIN, DEVELOPER o AUDITOR (RN08) |
| `activo` | integer | No |  | 1 | 1 = activo, 0 = deshabilitado |
| `creado_en` | character varying(19) | No |  |  | Fecha y hora de creación (yyyy-MM-dd HH:mm:ss) |
| `ultimo_acceso` | character varying(19) | Sí |  |  | Fecha y hora del último inicio de sesión |

Restricciones: `CHECK (((rol)::text = ANY ((ARRAY['ADMIN'::character varying, 'DEVELOPER'::character varying, 'AUDITOR'::character varying])::text[])))`

Índices: `usuario_pkey (id)`; `usuario_username_key (username)`

#### Vistas

| Vista | Descripción |
|---|---|
| `v_indicadores_calidad` | Indicadores de los objetivos medibles: huérfanos (meta 0) y filas por minuto |
| `v_uso_diario` | Utilización del producto por día: ejecuciones, Dry Run, definitivas, errores, filas y usuarios activos |
| `v_uso_por_usuario` | Utilización del producto por usuario y rol |

### Diagrama entidad-relación

```mermaid
erDiagram
    api_token {
        integer id PK
        varchar usuario
        varchar nombre
        varchar prefijo
        varchar token_hash UK
        varchar creado_en
        varchar ultimo_uso
    }
    ejecucion {
        integer id PK
        varchar usuario
        varchar modo
        varchar estado
        varchar motor_origen
        varchar origen
        varchar motor_destino
        varchar destino
        varchar perfil
        integer tablas
        bigint filas
        integer columnas_enmascaradas
        bigint huerfanos
        bigint duracion_ms
        bigint filas_por_minuto
        varchar inicio
        varchar fin
        varchar mensaje
    }
    ejecucion_detalle {
        integer id PK
        integer ejecucion_id FK
        varchar tabla
        bigint filas
        text columnas
        varchar estado
        bigint duracion_ms
    }
    ejecucion_log {
        integer id PK
        integer ejecucion_id FK
        varchar linea
    }
    perfil {
        integer id PK
        varchar codigo UK
        varchar nombre
        varchar descripcion
    }
    perfil_regla {
        integer id PK
        integer perfil_id FK
        varchar patron
        varchar tecnica
        integer prioridad
    }
    usuario {
        integer id PK
        varchar username UK
        varchar nombre_completo
        varchar password_hash
        varchar rol
        integer activo
        varchar creado_en
        varchar ultimo_acceso
    }
    ejecucion ||--o{ ejecucion_detalle : "ejecucion_id"
    ejecucion ||--o{ ejecucion_log : "ejecucion_id"
    perfil ||--o{ perfil_regla : "perfil_id"
    usuario ||..o{ ejecucion : "username = usuario"
```

### Diagrama de clases

Generado a partir del código fuente (61 clases). Un diagrama por paquete:

<details><summary><b>model</b> (21 clases)</summary>

```mermaid
classDiagram
    class ApiToken {
        -int id
        -String username
        -String name
        -String prefix
        -String createdAt
        -String lastUsedAt
        +getId() int
        +setId(int) void
        +getUsername() String
        +setUsername(String) void
        +getName() String
        +setName(String) void
        +getPrefix() String
        +setPrefix(String) void
        +getCreatedAt() String
        +setCreatedAt(String) void
        +getLastUsedAt() String
        +setLastUsedAt(String) void
    }
    class ColumnInfo {
        -String name
        -int jdbcType
        -String typeName
        -int size
        -int decimalDigits
        -boolean nullable
        -boolean primaryKey
        -boolean unique
        -boolean autoIncrement
        -String referencesTable
        -String referencesColumn
        -boolean referencedByOthers
        +isForeignKey() boolean
        +isKeyColumn() boolean
        +isNumeric() boolean
        +isIntegral() boolean
        +isTemporal() boolean
        +isText() boolean
        +isBinary() boolean
        +getTypeLabel() String
        +getName() String
        +setName(String) void
        +getJdbcType() int
        +setJdbcType(int) void
        +getTypeName() String
        +...(19 más)
    }
    class ConnectionProfile {
        -Kind kind
        -DbEngine engine
        -String host
        -int port
        -String database
        -String schema
        -String user
        -transientString password
        -String extraParams
        -Path sqliteFile
        -String originalFileName
        +sqlite(Kind, Path, String)$ ConnectionProfile
        +toJdbcUrl() String
        -appendExtra(StringBuilder, char) void
        +describe() String
        +identity() String
        +getKind() Kind
        +setKind(Kind) void
        +getEngine() DbEngine
        +setEngine(DbEngine) void
        +getHost() String
        +setHost(String) void
        +getPort() int
        +setPort(int) void
        +getDatabase() String
        +...(14 más)
    }
    class DataRow {
        -List~String~ columns
        -Object[] values
        +copy() DataRow
        +getColumns() List~String~
        +get(int) Object
        +set(int, Object) void
        +getValues() Object[]
        +size() int
    }
    class DbEngine {
        <<enum>>
        -String label
        -int defaultPort
        +getLabel() String
        +getDefaultPort() int
        +getName() String
        +fromJdbcUrl(String)$ DbEngine
        +quote(String) String
        +randomFunction() String
        +columnType(ColumnInfo) String
    }
    class ExecutionDetail {
        -String table
        -long rows
        -String columns
        -String status
        -long millis
        +getTable() String
        +setTable(String) void
        +getRows() long
        +setRows(long) void
        +getColumns() String
        +setColumns(String) void
        +getStatus() String
        +setStatus(String) void
        +getMillis() long
        +setMillis(long) void
    }
    class ExecutionRecord {
        -int id
        -String username
        -String mode
        -String status
        -String sourceEngine
        -String source
        -String destinationEngine
        -String destination
        -String profile
        -int tables
        -long rows
        -int maskedColumns
        -long orphans
        -long durationMillis
        -long rowsPerMinute
        -String startedAt
        -String finishedAt
        -String message
        -List~ExecutionDetail~ details
        -List~String~ logLines
        +isDryRun() boolean
        +getModeLabel() String
        +getId() int
        +setId(int) void
        +getUsername() String
        +...(37 más)
    }
    class ForeignKeyInfo {
        <<record>>
        +getTable() String
        +getColumn() String
        +getRefTable() String
        +getRefColumn() String
        +getLabel() String
    }
    class JobResult {
        -String jobId
        -String username
        -String sourceDescription
        -String destinationDescription
        -volatileState state
        -volatileString currentTable
        -volatilelong rowsDone
        -volatilelong rowsTotal
        -volatileString errorMessage
        -volatilelong startedAtMillis
        -volatilelong finishedAtMillis
        -volatilePath outputFile
        -volatileInteger executionId
        -Map~String,TableResult~ tableResults
        -List~OrphanCheck~ orphanChecks
        -List~String~ logLines
        +log(String, String) void
        +getProgressPercent() int
        +getDurationMillis() long
        +getRowsPerMinute() long
        +getTotalOrphans() long
        +getMaskedColumnCount() int
        +isFinished() boolean
        +addRows(long) void
        +getJobId() String
        +...(26 más)
    }
    class MaskingJobConfig {
        -ConnectionProfile source
        -ConnectionProfile destination
        -SchemaInfo schema
        -List~String~ tables
        -Map~String,Rule~ rules
        -boolean createTables
        -boolean truncateTables
        -int batchSize
        -int dryRunLimit
        -String username
        -String profileName
        +techniqueFor(String, String) Technique
        +getSource() ConnectionProfile
        +setSource(ConnectionProfile) void
        +getDestination() ConnectionProfile
        +setDestination(ConnectionProfile) void
        +getSchema() SchemaInfo
        +setSchema(SchemaInfo) void
        +getTables() List~String~
        +setTables(List~String~) void
        +getRules() Map~String,Rule~
        +setRules(Map~String, Rule~) void
        +isCreateTables() boolean
        +setCreateTables(boolean) void
        +isTruncateTables() boolean
        +...(9 más)
    }
    class MaskingProfile {
        -int id
        -String code
        -String name
        -String description
        -List~ProfileRule~ rules
        +rule(String, Technique) MaskingProfile
        +match(String) ProfileRule
        +getId() int
        +setId(int) void
        +getCode() String
        +setCode(String) void
        +getName() String
        +setName(String) void
        +getDescription() String
        +setDescription(String) void
        +getRules() List~ProfileRule~
    }
    class OrphanCheck {
        <<record>>
        +getForeignKey() String
        +getOrphans() long
        +isOk() boolean
    }
    class RoleEnum {
        <<enum>>
        -String label
        -String description
        +getLabel() String
        +getDescription() String
        +getName() String
    }
    class RowPreview {
        -String table
        -List~String~ columns
        -List~String~ techniques
        -List~List~ originalRows
        -List~List~ maskedRows
        -List~String~ notes
        -long totalRows
        +addRow(List~String~, List~String~) void
        +isChanged(int, int) boolean
        +getChangedMatrix() List~List~
        +getTable() String
        +getColumns() List~String~
        +getTechniques() List~String~
        +getOriginalRows() List~List~
        +getMaskedRows() List~List~
        +getNotes() List~String~
        +getSampleSize() int
        +getTotalRows() long
        +setTotalRows(long) void
    }
    class Rule {
        -String table
        -String column
        -Technique technique
        -Source source
        -String reason
        +key(String, String)$ String
        +getKey() String
        +getTable() String
        +setTable(String) void
        +getColumn() String
        +setColumn(String) void
        +getTechnique() Technique
        +setTechnique(Technique) void
        +getSource() Source
        +setSource(Source) void
        +getReason() String
        +setReason(String) void
    }
    class SchemaInfo {
        -DbEngine engine
        -String productName
        -Map~String,TableInfo~ tables
        -List~String~ warnings
        +getTable(String) TableInfo
        +getAllForeignKeys() List~ForeignKeyInfo~
        +getTotalRows() long
        +getEngine() DbEngine
        +getProductName() String
        +getTables() Map~String,TableInfo~
        +getTableList() List~TableInfo~
        +getWarnings() List~String~
    }
    class TableInfo {
        -String name
        -List~ColumnInfo~ columns
        -List~ForeignKeyInfo~ foreignKeys
        -long rowCount
        +getColumn(String) ColumnInfo
        +getPrimaryKeyColumns() List~String~
        +hasPrimaryKey() boolean
        +getName() String
        +getColumns() List~ColumnInfo~
        +getForeignKeys() List~ForeignKeyInfo~
        +getRowCount() long
        +setRowCount(long) void
    }
    class TableResult {
        -String table
        -long rows
        -long millis
        -String status
        -Map~String,String~ maskedColumns
        +getColumnsSummary() String
        +getTable() String
        +getRows() long
        +setRows(long) void
        +getMillis() long
        +setMillis(long) void
        +getStatus() String
        +setStatus(String) void
        +getMaskedColumns() Map~String,String~
    }
    class Technique {
        <<enum>>
        -Family family
        -String label
        -String description
        -boolean deterministic
        +parse(String)$ Technique
        +getFamily() Family
        +getLabel() String
        +getFullLabel() String
        +getDescription() String
        +isDeterministic() boolean
        +isMasking() boolean
        +getName() String
    }
    class UsageStats {
        -int days
        -String from
        -String generatedAt
        -Map~String,Object~ kpis
        -List~Map~ byDay
        -List~Map~ byEngine
        -List~Map~ byTechnique
        -List~Map~ byProfile
        -List~Map~ byUser
        -List~Map~ topTables
        +getDays() int
        +setDays(int) void
        +getFrom() String
        +setFrom(String) void
        +getGeneratedAt() String
        +setGeneratedAt(String) void
        +getKpis() Map~String,Object~
        +getByDay() List~Map~
        +getByEngine() List~Map~
        +getByTechnique() List~Map~
        +getByProfile() List~Map~
        +getByUser() List~Map~
        +getTopTables() List~Map~
    }
    class User {
        -int id
        -String username
        -String fullName
        -String passwordHash
        -RoleEnum role
        -boolean active
        -String createdAt
        -String lastLogin
        +verifyPassword(String) boolean
        +hashPassword(String)$ String
        +getId() int
        +setId(int) void
        +getUsername() String
        +setUsername(String) void
        +getFullName() String
        +setFullName(String) void
        +getPasswordHash() String
        +setPasswordHash(String) void
        +getRole() RoleEnum
        +setRole(RoleEnum) void
        +isActive() boolean
        +setActive(boolean) void
        +getCreatedAt() String
        +setCreatedAt(String) void
        +getLastLogin() String
        +...(3 más)
    }
    ConnectionProfile --> DbEngine
    ExecutionRecord --> ExecutionDetail
    JobResult --> OrphanCheck
    JobResult --> TableResult
    MaskingJobConfig --> ConnectionProfile
    MaskingJobConfig --> Rule
    MaskingJobConfig --> SchemaInfo
    Rule --> Technique
    SchemaInfo --> DbEngine
    SchemaInfo --> TableInfo
    TableInfo --> ColumnInfo
    TableInfo --> ForeignKeyInfo
    User --> RoleEnum
```

</details>

<details open><summary><b>masking</b> (6 clases)</summary>

```mermaid
classDiagram
    class DeterministicHmacMasker {
        -Technique technique
        -DeterministicHashService hash
        +transform(Object) Object
        -daysFor(LocalDate) int
        -shiftDate(Object) Object
        -factorFor(BigDecimal) BigDecimal
        -perturbNumber(Object) Object
    }
    class FpeFf1Masker {
        -Technique technique
        -ColumnInfo column
        -FormatPreservingService fpe
        +transform(Object) Object
        -transformNumber(Number) Object
        +getColumn() ColumnInfo
    }
    class ITransformer {
        <<interface>>
        +transform(Object) Object
    }
    class ShufflingMasker {
        -List~Object~ pool
        -Random random
        -int next
        +transform(Object) Object
    }
    class SubstitutionMasker {
        -Technique technique
        -ColumnInfo column
        -DeterministicHashService hash
        -FakeDataGeneratorService faker
        +transform(Object) Object
    }
    class TransformerFactory {
        -DeterministicHashService hash
        -FormatPreservingService fpe
        -FakeDataGeneratorService faker
        +create(Technique, ColumnInfo, Supplier~List~) ITransformer
        +create(Technique, ColumnInfo) ITransformer
        +getHashService() DeterministicHashService
        +getFormatPreservingService() FormatPreservingService
    }
    ITransformer <|.. DeterministicHmacMasker
    ITransformer <|.. FpeFf1Masker
    ITransformer <|.. ShufflingMasker
    ITransformer <|.. SubstitutionMasker
```

</details>

<details><summary><b>service</b> (9 clases)</summary>

```mermaid
classDiagram
    class DemoDatabaseBuilder {
        -Faker faker
        -Random random
        +generate() Dataset
        -put(Dataset, String, List~Object[]~, String...)$ void
        -uniqueDni(Set~String~) String
        -uniqueEmail(Set~String~, String, String) String
        -phone() String
        -address() String
        -digits(int) String
        -card(String) String
        -money(int, int) BigDecimal
        -date(int, int) String
        +createSqlite(Path)$ void
        +writeSqlScript(DbEngine, Path)$ void
        -literal(Object)$ String
        +main(String[])$ void
    }
    class DeterministicHashService {
        -byte[] key
        -ThreadLocal~Mac~ mac
        +hmac(String, String) byte[]
        +seed(String, String) long
        +intInRange(String, String, int, int) int
        +hex(String, String, int) String
        +deriveKey(String, int) byte[]
    }
    class FakeDataGeneratorService {
        -ThreadLocal~SeededFaker~ fakers
        -faker(long) Faker
        +firstName(long) String
        +lastName(long) String
        +fullName(long) String
        +address(long) String
        +city(long) String
        +company(long) String
        +sentence(long) String
        +email(long, String, int) String
    }
    class FormatPreservingService {
        -DeterministicHashService hashService
        -byte[] ff1Key
        +maskDni(String) String
        +dniCheckCharacter(String, boolean)$ char
        +maskCard(String) String
        +luhnCheckDigit(String)$ char
        +isValidLuhn(String)$ boolean
        +maskDigits(String) String
        +maskNumericDigits(String, String) String
        +encryptDigits(String, String, boolean) String
        -ff1(String, String) String
        -hmacDigits(String, String, boolean) String
        -reinsertDigits(String, String)$ String
    }
    class JobManager {
        -MaskingEngine engine
        -AuditExecutionLogDAO auditDao
        -Path tempDir
        -ExecutorService workers
        -ScheduledExecutorService janitor
        -Map~String,JobResult~ jobs
        -volatileRunnable onHistoryChanged
        +setOnHistoryChanged(Runnable) void
        +submit(MaskingJobConfig) JobResult
        +runNow(MaskingJobConfig) JobResult
        -run(MaskingJobConfig, JobResult) void
        -saveHistory(MaskingJobConfig, JobResult) void
        +recordDryRun(MaskingJobConfig, int, long, int, long, String) void
        +get(String) JobResult
        -format(long)$ String
        +deleteQuietly(Path)$ void
        +shutdown() void
    }
    class MaskingEngine {
        -TransformerFactory transformerFactory
        +executePipeline(MaskingJobConfig, JobResult) void
        -prepareDestination(MaskingJobConfig, SchemaInfo, List~String~, DestinationDatabaseWriterDAO, JobResult) void
        -processTable(MaskingJobConfig, TableInfo, SourceDatabaseReaderDAO, DestinationDatabaseWriterDAO, JobResult) void
        -verifyReferentialIntegrity(SchemaInfo, List~String~, DestinationDatabaseWriterDAO, JobResult) void
        +executeDryRun(MaskingJobConfig) List~RowPreview~
        -format(DataRow)$ List~String~
        +display(Object)$ String
    }
    class MaskingProfiles {
        +defaults()$ List~MaskingProfile~
    }
    class SchemaInspectorService {
        -d(String, Technique, String)$ Detection
        +inspect(Connection, DbEngine) SchemaInfo
        -safeString(ResultSet, String)$ String
        -readUniqueColumns(DatabaseMetaData, String, String, TableInfo)$ void
        -normalizeType(ColumnInfo, DbEngine)$ void
        +normalizeName(String)$ String
        +suggestRules(SchemaInfo, SourceDatabaseReaderDAO, MaskingProfile) Map~String,Rule~
        -nameLooksLikeIdentityDocument(String)$ boolean
        -adjustForColumn(Technique, ColumnInfo)$ Technique
        +isCompatible(Technique, ColumnInfo)$ boolean
        -detectByValues(TableInfo, ColumnInfo, SourceDatabaseReaderDAO) Rule
        +validate(SchemaInfo, Map~String, Rule~) ValidationResult
        +topologicalOrder(SchemaInfo, List~String~)$ List~String~
    }
    class UsageService {
        -UsageStatsDAO dao
        -TtlCache~Integer,UsageStats~ cache
        +stats(int) UsageStats
        +invalidate() void
    }
    FormatPreservingService --> DeterministicHashService
    JobManager --> MaskingEngine
```

</details>

<details><summary><b>dao</b> (9 clases)</summary>

```mermaid
classDiagram
    class ApiTokenDAO {
        -AppDatabase db
        +create(String, String) String
        +authenticate(String) String
        +list(String) List~ApiToken~
        +revoke(String, int) boolean
    }
    class AppDatabase {
        -HikariDataSource dataSource
        -DbEngine engine
        +getConnection() Connection
        +getEngine() DbEngine
        +now()$ String
        +initSchema() void
        +close() void
    }
    class AuditExecutionLogDAO {
        -AppDatabase db
        +insert(ExecutionRecord) int
        -truncate(String, int)$ String
        -map(ResultSet)$ ExecutionRecord
        +search(String, String, String, int) List~ExecutionRecord~
        +findById(int) ExecutionRecord
        +totals() long[]
    }
    class ConnectionManager {
        +openSource(ConnectionProfile)$ Connection
        +openDestination(ConnectionProfile)$ Connection
        +test(ConnectionProfile)$ String
        -credentials(ConnectionProfile)$ Properties
        +closeQuietly(AutoCloseable)$ void
    }
    class DestinationDatabaseWriterDAO {
        -Connection conn
        -DbEngine engine
        +tableExists(String) boolean
        +createTable(TableInfo, Set~String~) void
        +truncate(List~String~) void
        +columnTypes(String) Map~String,Integer~
        +inserter(String, List~String~) BatchInserter
        +countOrphans(ForeignKeyInfo) long
        +setForeignKeyChecks(boolean) void
        +rollbackQuietly() void
    }
    class MaskingProfileDAO {
        -AppDatabase db
        -TtlCache~String,List~ cache
        +seed(List~MaskingProfile~) void
        +findAll() List~MaskingProfile~
        -loadAll() List~MaskingProfile~
        +findByCode(String) MaskingProfile
    }
    class SourceDatabaseReaderDAO {
        -Connection conn
        -DbEngine engine
        +countRows(String) long
        -selectList(List~String~) String
        +streamRows(String, List~String~, int, RowHandler) void
        +sampleRows(String, List~String~, int) List~Object[]~
        +sampleColumnValues(String, String, int) List~String~
        +readColumnValues(String, String) List~Object~
    }
    class UsageStatsDAO {
        -AppDatabase db
        +load(int) UsageStats
        -kpis(Connection, String, UsageStats) void
        -byDay(Connection, String, LocalDate, LocalDate, UsageStats) void
        -grouped(Connection, String, String, UsageStats, String) void
        -byTechnique(Connection, String, UsageStats) void
        -byUser(Connection, String, UsageStats) void
        -topTables(Connection, String, UsageStats) void
    }
    class UserAccountDAO {
        -AppDatabase db
        -map(ResultSet)$ User
        +findByUsername(String) User
        +findById(int) User
        +findAll() List~User~
        +count() int
        +create(String, String, String, RoleEnum) void
        +updatePassword(int, String) void
        +updateRoleAndStatus(int, RoleEnum, boolean) void
        +touchLastLogin(int) void
        +countActiveAdmins() int
    }
    ApiTokenDAO --> AppDatabase
    AuditExecutionLogDAO --> AppDatabase
    MaskingProfileDAO --> AppDatabase
    UsageStatsDAO --> AppDatabase
    UserAccountDAO --> AppDatabase
```

</details>

<details><summary><b>web</b> (13 clases)</summary>

```mermaid
classDiagram
    class ApiServlet {
        #doGet(HttpServletRequest, HttpServletResponse) void
        #doPost(HttpServletRequest, HttpServletResponse) void
        -me(User)$ Map~String,Object~
        -profiles()$ List~Map~
        -executions(int)$ List~Map~
        -sqlite(HttpServletRequest, HttpServletResponse, User, String) void
        -receiveSqlite(HttpServletRequest)$ Path
        -analysis(String, MaskingJobConfig, SchemaInspectorService.ValidationResult)$ Map~String,Object~
        -dryRun(HttpServletRequest, HttpServletResponse, MaskingJobConfig, SchemaInspectorService.ValidationResult)$ void
        -execute(HttpServletResponse, MaskingJobConfig, String)$ void
        -route(HttpServletRequest)$ String
        -fileName(HttpServletRequest)$ String
        -allowed(HttpServletResponse, User, RoleEnum[])$ boolean
        -version()$ String
    }
    class AppContext {
        -volatileAppContext instance$
        -AppConfig config
        -AppDatabase database
        -UserAccountDAO userDao
        -AuditExecutionLogDAO auditDao
        -MaskingProfileDAO profileDao
        -ApiTokenDAO apiTokenDao
        -UsageService usageService
        -SchemaInspectorService schemaInspector
        -MaskingEngine maskingEngine
        -JobManager jobManager
        -seedUsers() void
        +init()$ AppContext
        +get()$ AppContext
        +shutdown()$ void
        +getConfig() AppConfig
        +getUserDao() UserAccountDAO
        +getAuditDao() AuditExecutionLogDAO
        +getProfileDao() MaskingProfileDAO
        +getApiTokenDao() ApiTokenDAO
        +getUsageService() UsageService
        +getSchemaInspector() SchemaInspectorService
        +getMaskingEngine() MaskingEngine
        +getJobManager() JobManager
    }
    class AppContextListener {
        +contextInitialized(ServletContextEvent) void
        +contextDestroyed(ServletContextEvent) void
        +sessionDestroyed(HttpSessionEvent) void
    }
    class AuthServlet {
        -Map~String,Attempts~ attempts
        #doGet(HttpServletRequest, HttpServletResponse) void
        #doPost(HttpServletRequest, HttpServletResponse) void
        -login(HttpServletRequest, HttpServletResponse) void
        -logout(HttpServletRequest, HttpServletResponse) void
    }
    class ConnectionServlet {
        #doGet(HttpServletRequest, HttpServletResponse) void
        #doPost(HttpServletRequest, HttpServletResponse) void
        -useDemo(HttpServletRequest, HttpServletResponse) void
        -upload(HttpServletRequest, HttpServletResponse) void
        -server(HttpServletRequest, HttpServletResponse, boolean) void
        -setSource(HttpServletRequest, ConnectionProfile)$ void
        -clearSource(HttpSession)$ void
        -fail(HttpServletRequest, HttpServletResponse, String)$ void
    }
    class DashboardServlet {
        #doGet(HttpServletRequest, HttpServletResponse) void
    }
    class MaskingJobServlet {
        -Gson gson
        #doGet(HttpServletRequest, HttpServletResponse) void
        #doPost(HttpServletRequest, HttpServletResponse) void
        -prepare(HttpServletRequest, HttpServletResponse) MaskingJobConfig
        -dryRun(HttpServletRequest, HttpServletResponse) void
        -execute(HttpServletRequest, HttpServletResponse) void
        -fail(HttpServletRequest, HttpServletResponse, String)$ void
        -ownJob(HttpServletRequest) JobResult
        -showJob(HttpServletRequest, HttpServletResponse) void
        -jobStatus(HttpServletRequest, HttpServletResponse) void
        -download(HttpServletRequest, HttpServletResponse) void
    }
    class ReportServlet {
        #doGet(HttpServletRequest, HttpServletResponse) void
        -list(HttpServletRequest, HttpServletResponse) void
        -detail(HttpServletRequest, HttpServletResponse) void
        -csvWriter(HttpServletResponse, String)$ PrintWriter
        -row(PrintWriter, Object...)$ void
        -executionCsv(HttpServletRequest, HttpServletResponse) void
        -historyCsv(HttpServletRequest, HttpServletResponse) void
    }
    class SchemaServlet {
        #doGet(HttpServletRequest, HttpServletResponse) void
        -inspect(HttpSession, ConnectionProfile, MaskingProfile) void
        #doPost(HttpServletRequest, HttpServletResponse) void
        -save(HttpServletRequest, HttpSession, SchemaInfo) boolean
    }
    class SecurityFilter {
        #doFilter(HttpServletRequest, HttpServletResponse, FilterChain) void
        -handle(HttpServletRequest, HttpServletResponse, FilterChain, String) void
        -bearerUser(HttpServletRequest)$ User
        -isAjax(HttpServletRequest)$ boolean
        -addSecurityHeaders(HttpServletResponse)$ void
    }
    class UsageServlet {
        #doGet(HttpServletRequest, HttpServletResponse) void
    }
    class UserServlet {
        #doGet(HttpServletRequest, HttpServletResponse) void
        #doPost(HttpServletRequest, HttpServletResponse) void
        -create(HttpServletRequest) void
        -update(HttpServletRequest) void
        -reset(HttpServletRequest) void
        -createToken(HttpServletRequest, HttpServletResponse) void
        -revokeToken(HttpServletRequest, HttpServletResponse) void
        -changeOwnPassword(HttpServletRequest, HttpServletResponse) void
    }
    class WebUtil {
        +currentUser(HttpServletRequest)$ User
        +username(HttpServletRequest)$ String
        +flash(HttpServletRequest, String, String)$ void
        -takeFlash(HttpServletRequest)$ List~Flash~
        +csrfToken(HttpSession)$ String
        +validCsrf(HttpServletRequest)$ boolean
        +render(HttpServletRequest, HttpServletResponse, String, String)$ void
        +redirect(HttpServletRequest, HttpServletResponse, String)$ void
        +param(HttpServletRequest, String)$ String
        +intParam(HttpServletRequest, String, int)$ int
        +resetWorkspace(HttpSession)$ void
    }
```

</details>

<details><summary><b>config</b> (1 clases)</summary>

```mermaid
classDiagram
    class AppConfig {
        -volatileAppConfig instance$
        -String masterSalt
        -boolean saltFromEnvironment
        -String appDbUrl
        -String appDbUser
        -String appDbPassword
        -Path dataDir
        -Path tempDir
        -String adminPassword
        -boolean seedDemoUsers
        -long maxUploadBytes
        +get()$ AppConfig
        -env(String, String)$ String
        +getMasterSalt() String
        +isSaltFromEnvironment() boolean
        +getAppDbUrl() String
        +getAppDbUser() String
        +getAppDbPassword() String
        +getDataDir() Path
        +getTempDir() Path
        +getAdminPassword() String
        +isDefaultAdminPassword() boolean
        +isSeedDemoUsers() boolean
        +getMaxUploadBytes() long
        +getDemoDatabasePath() Path
    }
```

</details>

<details><summary><b>support</b> (2 clases)</summary>

```mermaid
classDiagram
    class TelemetryService {
        -long startedAtMillis
        -LongAdder httpRequests
        -LongAdder[] httpByStatusClass
        -LongAdder apiRequests
        -LongAdder loginsOk
        -LongAdder loginsFailed
        -LongAdder jobsCompleted
        -LongAdder jobsFailed
        -LongAdder dryRuns
        -LongAdder rowsMasked
        -long[] latenciesMicros
        -int latencyPos
        -int latencyCount
        -List~TtlCache~ caches
        +get()$ TelemetryService
        +recordHttp(boolean, int, long) void
        +recordLogin(boolean) void
        +recordJob(boolean, long) void
        +recordDryRun() void
        +snapshot() Map~String,Object~
        +prometheus() String
        -counter(StringBuilder, String, String, Object)$ void
        -gauge(StringBuilder, String, String, Object)$ void
        -round(double)$ double
    }
    class TtlCache {
        -String name
        -long ttlMillis
        -int maxEntries
        -Map~K,Entry~ entries
        -LongAdder hits
        -LongAdder misses
        +get(K, Loader~V, E~) ~EextendsException~V
        -evict(long) void
        +invalidate(K) void
        +clear() void
        +getName() String
        +getHits() long
        +getMisses() long
        +getSize() int
        +getTtlSeconds() long
        +getHitRate() double
    }
```

</details>

### Diagrama de componentes

![Diagrama de componentes](docs/diagramas/svg/componentes.svg)

### Diagrama de despliegue

![Diagrama de despliegue en Railway](docs/diagramas/svg/despliegue.svg)

Otros diagramas UML (casos de uso, secuencia, actividad, paquetes): [`docs/diagramas/svg`](docs/diagramas/svg).

<!-- DOCS-AUTO:FIN -->
