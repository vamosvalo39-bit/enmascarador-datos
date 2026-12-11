# Manual de usuario

**Enmascarador de Datos en BD** convierte los datos personales de una base de datos (DNI, nombres, correos, tarjetas,
teléfonos…) en datos ficticios que se ven y se comportan como los reales, para usarlos en desarrollo, pruebas y
capacitación sin exponer a nadie (Ley N.° 29733).

- Aplicación: <https://enmascarador-datos-production-d0bbef64.up.railway.app>
- La base de origen se abre siempre en **solo lectura**: el enmascarado se escribe en otra base o en un archivo nuevo.

## 1. Roles

| Rol | Puede |
|---|---|
| **Administrador / DBA** | Todo: conectar, mapear, simular, **ejecutar**, ver historial y utilización, gestionar usuarios |
| **Desarrollador / Tester** | Conectar el origen, revisar el mapeo y **simular** (Dry Run). No ejecuta el enmascaramiento definitivo |
| **Auditor de cumplimiento** | Ver el **historial**, los reportes CSV y el **dashboard de utilización** |

## 2. Iniciar sesión

Escriba su usuario y contraseña. Tras **5 intentos fallidos** el usuario se bloquea 5 minutos, y la sesión se cierra
sola tras **30 minutos** sin actividad.

![Inicio de sesión](capturas/01_login.png)

El **panel principal** muestra los totales y los cuatro pasos del flujo de trabajo.

![Panel principal](capturas/02_panel.png)

## 3. Flujo de enmascaramiento

### Paso 1 · Conectar la base de origen

Elija una de tres opciones:

- **BD demo FinanTech**: datos ficticios para probar (8 tablas, 12 180 registros).
- **Archivo SQLite** (máximo 50 MB): se valida y se borra del servidor al terminar.
- **Servidor MySQL o PostgreSQL**: host, puerto, base, usuario y contraseña. Use un usuario con permiso solo de lectura.

![Conexión a la BD demo](capturas/03_conexion_demo.png)
![Conexión a un servidor](capturas/04_conexion_servidor.png)

### Paso 2 · Revisar el mapeo de columnas

El sistema detecta las columnas sensibles por su **nombre**, su **tipo** y una **muestra de valores**, y sugiere una
técnica para cada una. Puede aplicar un **perfil** (Bancario, Salud, Retail) y cambiar cualquier técnica.

![Resumen del mapeo](capturas/05_mapeo_resumen.png)
![Mapeo de la tabla clientes](capturas/06_mapeo_clientes.png)

| Técnica | Qué hace | Ejemplo |
|---|---|---|
| Sustitución | Nombre, correo o dirección ficticios en español | Alfonso Espino → Ana María Burgos |
| Formato preservado (FF1) | Mismo formato y longitud; tarjetas con el mismo banco y dígito Luhn válido | 32938038 → 44972840 |
| Ofuscación | Fechas ±180 días, números ±15 % | 1996-06-01 → 1996-08-14 |
| Mezcla | Permuta los valores dentro de la columna (conserva el promedio) | saldos |
| Copiar | Sin cambios (IDs y datos no sensibles) | id |

El mismo valor se enmascara siempre igual en todas las tablas, así que las relaciones entre tablas no se rompen.

![Perfiles y técnicas](capturas/07_perfiles.png)

### Paso 3 · Simular (Dry Run)

Muestra de 5 a 100 filas por tabla con el **Antes** y el **Después**; las celdas que cambian se resaltan. No escribe
nada en ninguna base.

![Dry Run](capturas/08_dryrun.png)

### Paso 4 · Ejecutar (solo Administrador)

Elija el destino: un **archivo SQLite descargable** o un **servidor MySQL / PostgreSQL** distinto del origen. El proceso
corre en segundo plano con barra de avance y log; al terminar verifica cada clave foránea (meta: **0 huérfanos**).

![Ejecutar](capturas/09_ejecutar.png)
![Resultado](capturas/10_progreso_resultado.png)
![Log de la ejecución](capturas/11_progreso_log.png)

## 4. Historial y reportes (Administrador, Auditor)

Filtre por usuario, modo o estado; abra el detalle con las técnicas por tabla y el log, y descargue el **reporte CSV**
de una ejecución o del historial completo. Los reportes no contienen datos personales ni la semilla.

![Historial](capturas/12_historial.png)
![Detalle de una ejecución](capturas/13_detalle_ejecucion.png)

## 5. Dashboard de utilización (Administrador, Auditor)

Menú **Utilización**. Elija el periodo (7, 30 o 90 días) y verá:

- **Indicadores**: ejecuciones, filas enmascaradas, huérfanos (meta 0), rendimiento (meta ≥ 10 000 filas/min), tasa de
  éxito, usuarios activos, peticiones e inicios de sesión.
- **Ejecuciones por día** (Dry Run, definitivas y con error), **columnas por técnica** y **ejecuciones por motor**.
- **Uso por usuario**, **tablas más enmascaradas** y **perfiles usados**.
- **Telemetría del servidor**: latencia media y p95, respuestas 4xx/5xx, memoria, y aciertos de las **cachés**.
  El enlace **/metrics** entrega las mismas métricas en formato Prometheus.

![Dashboard de utilización](capturas/15_utilizacion.png)

## 6. Usuarios (Administrador)

Cree usuarios, cambie su rol, desactívelos o restablezca su contraseña.

![Usuarios](capturas/14_usuarios.png)

## 7. Mi cuenta y tokens de acceso

Cambie su contraseña y cree **tokens de acceso** para usar el Enmascarador desde **Visual Studio Code**, la **CLI** o
un **agente de IA** (Claude Code). El token se muestra una sola vez; puede revocarlo cuando quiera.

![Tokens de acceso](capturas/16_tokens_api.png)

Guía completa de las integraciones: [INTEGRACIONES.md](INTEGRACIONES.md).

## 8. Preguntas frecuentes

| Pregunta | Respuesta |
|---|---|
| ¿Se puede revertir el enmascaramiento? | No sin la semilla secreta del servidor, que nunca se guarda en la BD ni en los logs. |
| ¿Se modifica mi base original? | No. El origen se abre en solo lectura y el resultado va a otra base o archivo. |
| ¿Si ejecuto dos veces sale lo mismo? | Sí: es determinista. El mismo DNI siempre da el mismo DNI enmascarado. |
| ¿Por qué un Desarrollador no puede ejecutar? | Regla RN08: solo el Administrador escribe el resultado definitivo. |
| ¿Qué pasa con mi archivo SQLite subido? | Se borra del servidor al terminar la ejecución o al cerrar sesión (RN06). |
