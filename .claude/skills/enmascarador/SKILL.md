---
name: enmascarador
description: Enmascara datos sensibles de bases SQLite con el Enmascarador de Datos en BD (proyecto del grupo 9, UPT). Úsalo cuando el usuario pida detectar columnas sensibles (DNI, nombres, correos, tarjetas, teléfonos), simular (Dry Run) o generar una copia enmascarada de una base .db/.sqlite para desarrollo, pruebas o capacitación, o consultar el historial, el uso o la telemetría del Enmascarador.
---

# Enmascarador de Datos en BD

Este skill usa la CLI del proyecto (`integraciones/cli/enmascarador.js`), que llama a la API REST v1 de la aplicación
desplegada. El enmascaramiento es determinista (HMAC-SHA256 + FF1): el mismo valor produce el mismo resultado en todas
las tablas, así que las claves foráneas se conservan (meta: 0 registros huérfanos).

## Antes de empezar

1. Necesitas Node.js 18 o superior.
2. Verifica que existan las variables de entorno:
   - `ENMASCARADOR_TOKEN`: token personal del usuario (empieza con `enm_`). Si falta, **pídeselo al usuario**: se crea en
     la aplicación web, en «Mi cuenta» → «Tokens de acceso». Nunca lo escribas en archivos del repositorio ni lo muestres.
   - `ENMASCARADOR_URL` (opcional): por defecto `https://enmascarador-datos-production-d0bbef64.up.railway.app`.
3. Comprueba la conexión y el rol: `node integraciones/cli/enmascarador.js yo`.
   - Solo el rol **Administrador** puede ejecutar `enmascarar` (regla RN08). El **Desarrollador** puede `analizar` y `dryrun`.
     El **Auditor** puede ver `historial`, `uso` y `telemetria`.

## Flujo recomendado

Sigue siempre este orden y muéstrale al usuario el resultado de cada paso antes del siguiente:

1. **Detectar** columnas sensibles:
   `node integraciones/cli/enmascarador.js analizar <archivo.db> [--perfil BANCARIO|SALUD|RETAIL]`
   Resume cuántas columnas son sensibles y con qué técnica. Si hay errores de reglas, detente y explícalos.
2. **Simular** (no escribe nada):
   `node integraciones/cli/enmascarador.js dryrun <archivo.db> --limite 5`
   Enseña 2 o 3 filas «antes / después» de la tabla principal.
3. **Enmascarar** solo si el usuario lo confirma explícitamente:
   `node integraciones/cli/enmascarador.js enmascarar <archivo.db> [--salida ruta.db]`
   Genera `<archivo>_enmascarado.db` junto al original; **el original nunca se modifica**. No uses `--forzar` sin permiso
   del usuario, porque reemplaza un archivo existente.
4. **Verificar**: informa filas, columnas enmascaradas y huérfanos. El código de salida 3 significa que hubo registros
   huérfanos: avisa al usuario y no des la copia por buena.

Agrega `--json` a cualquier comando cuando necesites procesar la salida.

## Otros comandos

| Comando | Para qué |
|---|---|
| `salud` | ¿El servidor está en línea? (no requiere token) |
| `perfiles` | Perfiles disponibles: Bancario, Salud, Retail |
| `historial --limite 10` | Últimas ejecuciones con estado, filas y huérfanos |
| `uso --dias 7\|30\|90` | Estadísticas de utilización del producto |
| `telemetria` | Peticiones, latencia p95, errores, memoria y cachés del servidor |

## Reglas

- Trabaja solo con archivos que el usuario indique. No subas bases de datos que no sean SQLite (máximo 50 MB).
- Nunca muestres el token ni lo guardes en el repositorio.
- No inventes resultados: si un comando falla, muestra el mensaje de error tal como llega (código 2 = error de la API).
