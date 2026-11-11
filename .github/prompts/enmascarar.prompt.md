---
description: Detecta, simula y enmascara una base SQLite con el Enmascarador de Datos en BD
agent: enmascarador-dba
argument-hint: ruta de la base SQLite (por defecto docs/sql/finantech_demo.db)
---

Prepara una copia enmascarada de la base SQLite indicada (si no se indica, usa `docs/sql/finantech_demo.db`).

1. Comprueba el rol con `node integraciones/cli/enmascarador.js yo`.
2. Ejecuta `analizar` y resume las columnas sensibles por tabla y su técnica.
3. Ejecuta `dryrun --limite 5` y muestra 3 filas antes / después de la tabla `clientes` (o la tabla principal).
4. Pregúntame si quiero continuar. Solo si respondo que sí, ejecuta `enmascarar` y verifica que haya 0 huérfanos.
5. Termina con un resumen: archivo generado, filas, columnas enmascaradas y número de ejecución.
