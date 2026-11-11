# Estándar de programación

Convenciones del **Enmascarador de Datos en BD**. Se aplican en tres niveles:

| Nivel | Herramienta | Cuándo |
|---|---|---|
| Editor | [`.editorconfig`](../.editorconfig) | Al escribir (VS Code, NetBeans, IntelliJ) |
| Build | Checkstyle con [`config/checkstyle.xml`](../config/checkstyle.xml) | En cada `mvnw verify`: **una violación detiene el build** |
| CI | `release.yml` y `vscode-extension.yml` en GitHub Actions | En cada push a `main` |

Para revisarlo en local: `mvnw.cmd checkstyle:check`.

## 1. Formato

- Codificación **UTF-8**, fin de línea LF y salto de línea al final de cada archivo.
- Sangría de **4 espacios** (2 en YAML, JSON y Terraform); nunca tabuladores.
- Líneas de **160 caracteres** como máximo; las cadenas SQL largas se parten con `+`.
- Sin espacios al final de la línea.
- Llaves siempre, incluso en `if` de una línea; la llave de apertura va en la misma línea.

## 2. Nombres

| Elemento | Convención | Ejemplo |
|---|---|---|
| Paquetes | minúsculas, bajo `pe.edu.upt.enmascarador` | `pe.edu.upt.enmascarador.masking` |
| Clases e interfaces | PascalCase; interfaces con prefijo `I` cuando son estrategias | `MaskingEngine`, `ITransformer` |
| Métodos y variables | camelCase, verbos para métodos | `executePipeline`, `rowsPerMinute` |
| Constantes | MAYÚSCULAS con `_` | `MAX_ATTEMPTS`, `TOKEN_PREFIX` |
| Tablas y columnas de la BD | minúsculas en español con `_` | `ejecucion_detalle.filas_por_minuto` |
| Pruebas | clase `…Test`; métodos en español que describen el comportamiento | `tokenSoloSeGuardaComoHashYSePuedeRevocar` |
| Vistas JSP | PascalCase terminado en `View` | `UsageDashboardView.jsp` |

El código (clases y métodos) usa nombres en inglés; los textos visibles, los mensajes de log, la BD y la documentación, en español.

## 3. Arquitectura (monolito modular en capas)

Cada paquete es una capa y **solo depende de las capas inferiores**:

```
web  →  service / masking  →  dao  →  model
                support (caché y telemetría): lo usan todas las capas
```

- `web`: Servlets (controladores), filtro de seguridad y API REST. Sin SQL.
- `service`: reglas de negocio y el motor (pipeline ETL).
- `masking`: una clase por técnica que implementa `ITransformer` (patrón **Strategy**); `TransformerFactory` las crea (**Factory**).
- `dao`: todo el SQL, siempre con `PreparedStatement` y parámetros (`?`). Nunca se concatena un valor del usuario en SQL.
- `model`: clases de datos sin lógica de acceso.
- `support`: utilidades transversales (`TtlCache`, `TelemetryService`).

## 4. Documentación

- Toda clase pública tiene **Javadoc** que explica su responsabilidad (Checkstyle lo exige). El Javadoc se publica en GitHub Pages.
- Los métodos públicos no evidentes llevan Javadoc; los comentarios dentro del código explican el **porqué**, no el qué.
- Las reglas de negocio se citan por su código del SRS (FD03): `RN01`, `RF009`, `RNF005`…

## 5. Seguridad

- Consultas parametrizadas siempre; identificadores escapados según el motor.
- Las salidas en JSP se escapan con `<c:out>` o `fn:escapeXml`.
- Formularios POST con token CSRF; la API usa tokens personales (`Authorization: Bearer`).
- Nunca se registran en logs contraseñas, tokens, credenciales de conexión, la semilla ni datos sensibles.
- Contraseñas con Argon2; tokens de API guardados como SHA-256.
- Sin JavaScript ni estilos en línea (la CSP los bloquea): todo va en `assets/app.js` y `assets/app.css`.

## 6. Manejo de errores y logs

- `SQLException` se propaga hasta el Servlet, que la convierte en `ServletException` o en un JSON `{"error": …}` en la API.
- Bloques `catch` vacíos solo con un comentario que explique por qué se ignora la excepción.
- Logs con Log4j 2 y parámetros (`LOG.info("{} creó…", usuario)`), nunca concatenando.

## 7. Pruebas

- JUnit 6 para Java (`src/test/java`) y `node --test` para la extensión de VS Code.
- Cada funcionalidad nueva incluye su prueba; los nombres describen el comportamiento esperado.
- Las pruebas de integración usan bases SQLite temporales (`@TempDir`), nunca bases reales.

## 8. Commits

- Mensajes en español con prefijo del tipo de cambio: `feat:`, `fix:`, `docs:`, `test:`, `ci:`, `build:`, `infra:`, `db:`.
- Un commit por tema; el mensaje describe el cambio en presente («agregar», «corregir»).
