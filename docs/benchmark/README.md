# Benchmark: Enmascarador de Datos vs productos similares

Comparamos nuestro producto con dos herramientas que **instalamos y probamos** sobre la **misma BD FinanTech**
(1 000 clientes, 1 500 cuentas, 1 000 tarjetas; 12 180 filas en 8 tablas):

| Producto | Fabricante | Tipo | Versión probada |
|---|---|---|---|
| **SQL Server Dynamic Data Masking (DDM)** | Microsoft | Enmascaramiento **dinámico** (oculta al leer) | SQL Server 2022 (16.0) |
| **PostgreSQL Anonymizer** | Dalibo (código abierto) | Enmascaramiento **estático** y dinámico | 3.2.3 sobre PostgreSQL 18 |
| **Enmascarador de Datos en BD** | Grupo 9 · UPT (código abierto, MIT) | Enmascaramiento **estático** (copia enmascarada) | 1.0.0 |

Otras herramientas del mercado (Oracle Data Masking, Delphix, Informatica, K2View, IBM InfoSphere Optim) son
comerciales y solo ofrecen demos con un vendedor. Se citan por su costo en el FD01, pero no se pudieron probar.

## Cómo reproducirlo

```bash
bash docs/benchmark/ejecutar_benchmark.sh
```

Requiere Docker y JDK 17. Levanta SQL Server 2022 y PostgreSQL Anonymizer en contenedores, carga FinanTech, ejecuta
los scripts de cada carpeta y guarda la salida completa en [`resultados/`](resultados):

| Archivo | Script |
|---|---|
| [1_sqlserver_ddm.txt](resultados/1_sqlserver_ddm.txt) | [sqlserver/01_ddm_prueba.sql](sqlserver/01_ddm_prueba.sql) |
| [2_pg_anonymizer.txt](resultados/2_pg_anonymizer.txt) | [pg_anonymizer/01_anon_prueba.sql](pg_anonymizer/01_anon_prueba.sql) |
| [3_enmascarador.txt](resultados/3_enmascarador.txt) | [BenchmarkComparativoTest.java](../../src/test/java/pe/edu/upt/enmascarador/service/BenchmarkComparativoTest.java) |

## Resultados

| Criterio | SQL Server DDM | PostgreSQL Anonymizer | **Enmascarador** |
|---|---|---|---|
| ¿El dato real sale de la BD? | ❌ **Sigue en la BD**; un `GRANT UNMASK` o un backup `.bak` lo expone | ✅ Se reemplaza | ✅ Se escribe una copia enmascarada; el origen se abre solo lectura |
| Ataque por inferencia | ❌ QA reconstruyó un DNI real en **44 consultas** `WHERE dni LIKE ...` | ✅ No aplica (dato reemplazado) | ✅ No aplica |
| Copia útil para desarrollo y QA | ❌ La copia queda con `xxxx`: **1 nombre distinto, 20 correos distintos, 1 fecha** en 1 000 filas | ⚠️ Datos realistas, pero en inglés | ✅ Datos realistas en español: *Ana María Burgos*, *Diego Sepúlveda* |
| Detección automática de columnas sensibles | ❌ No tiene (reglas manuales) | ⚠️ `anon.detect` encontró **solo `email`** (2 columnas) y marcó los `id` como falso positivo | ✅ **28 columnas** detectadas por nombre, tipo y muestra de valores |
| Idioma de los datos falsos | — | ❌ No soporta español (`es_ES is not a supported locale`) | ✅ Español (Perú) |
| Integridad referencial (FK por clave natural `cuentas.cliente_dni → clientes.dni`) | ✅ No cambia los datos | ❌ **Falla por la FK**; quitándola quedan **1 500 de 1 500 cuentas huérfanas** | ✅ **0 huérfanos** en 5 FK, sin quitar restricciones |
| Unicidad (`UNIQUE` en email) | ❌ En la copia, 20 correos distintos de 1 000 | ❌ Falló por correos duplicados en **2–3 de 5 intentos** | ✅ 1 000 de 1 000 distintos |
| Determinismo (mismo valor → mismo resultado) | — | ❌ Las funciones aleatorias dan otro valor en cada ejecución; `anon.hash` sí es determinista, pero da 64 caracteres hexadecimales | ✅ 1 000 de 1 000 DNI iguales entre dos ejecuciones (HMAC-SHA256) |
| Formato del DNI | ⚠️ `XXXXXX38` | ✅ 8 dígitos | ✅ 8 dígitos (FF1) |
| Tarjetas: dígito Luhn válido | ⚠️ `455788XXXXXX6400` (no es un número) | ❌ **≈ 56–58 %** válidas | ✅ **100 %** |
| Tarjetas: BIN (banco y marca) conservado | ✅ Muestra los 6 primeros dígitos | ❌ **0 %** (una Visa se convierte en Amex) | ✅ **100 %** |
| Tarjetas: longitud conservada | ✅ | ❌ ≈ 50 % | ✅ 100 % |
| Motores soportados | Solo SQL Server (y Azure SQL) | Solo PostgreSQL | **MySQL, PostgreSQL y SQLite** |
| Vista previa antes / después | ❌ | ❌ | ✅ Dry Run |
| Interfaz y reportes | ❌ Solo T-SQL | ❌ Solo SQL | ✅ Web, roles, historial y CSV |
| Rendimiento (12 180 filas) | — (no copia) | No medido | 318 ms (≈ 2,3 millones de filas/min) |
| Costo | Incluido en SQL Server (todas las ediciones desde 2016 SP1) | Gratis (PostgreSQL License) | Gratis (MIT) |

Las cifras de PostgreSQL Anonymizer varían un poco en cada ejecución porque sus funciones son aleatorias; los rangos
salen de varias corridas.

## Comparación directa: SQL Server DDM vs Enmascarador

El mismo cliente (id 1) visto por un usuario de QA o desarrollo:

| Campo | Dato real | Con SQL Server DDM | Con el Enmascarador |
|---|---|---|---|
| DNI | 32938038 | `XXXXXX38` | `44972840` |
| Nombre | Alfonso Espino Arroyo | `xxxx xxxx` | Ana María Burgos |
| Email | alfonso.espino@yahoo.es | `aXXX@XXXX.com` | ernesto.cerda.4ae0b5@demo.test |
| Teléfono | 964899104 | `XXXXXX104` | 996391587 |
| Fecha de nacimiento | 1996-06-01 | `1900-01-01` | desplazada ±180 días |
| Tarjeta | 4557889950107008 | `455788XXXXXX7008` | 4557889972334077 (Visa, Luhn válido) |

| Pregunta | SQL Server DDM | Enmascarador |
|---|---|---|
| ¿Dónde actúa? | Al **leer**: la tabla guarda el dato real y se oculta en el resultado de la consulta | Al **copiar**: se genera otra BD donde el dato real ya no existe |
| ¿Puede QA obtener el dato real? | **Sí**: con `WHERE dni LIKE ...` reconstruyó el DNI en 44 consultas; con `GRANT UNMASK` o un backup lo ve completo | **No**: el destino no contiene el valor original y el HMAC no es reversible sin la semilla |
| ¿Sirve la copia para probar el sistema? | No: 1 nombre y 20 correos distintos en 1 000 filas; se rompen `UNIQUE`, validaciones de formato y Luhn | Sí: 1 000 nombres y correos distintos, DNI de 8 dígitos y tarjetas válidas |
| ¿Se mantienen las relaciones? | Sí, porque no cambia los datos | Sí: el mismo DNI se enmascara igual en todas las tablas (0 huérfanos) |
| ¿Cuándo conviene? | Ocultar datos en pantalla a operadores **de producción** | Entregar una **copia** a desarrollo, QA o capacitación (Ley 29733) |
| Motores | Solo SQL Server / Azure SQL | MySQL, PostgreSQL y SQLite (SQL Server aún no) |

Son complementarios: DDM protege la **lectura en producción**; el Enmascarador protege la **copia fuera de producción**.

## Ventaja reconocida a la competencia

- **SQL Server DDM** no modifica los datos, así que los `JOIN` y las FK funcionan sin cambios (1 500 de 1 500 cuentas
  unidas). Sirve para ocultar datos en pantalla a usuarios de producción, que es otro caso de uso: no protege una copia
  entregada a desarrollo.
- **PostgreSQL Anonymizer** también ofrece enmascaramiento dinámico por rol y muestreo, y es una extensión madura
  dentro de PostgreSQL.

## Conclusión

Para el problema que resolvemos (entregar a desarrollo, QA o capacitación una **copia** de la BD sin datos
personales y que siga siendo útil), el Enmascarador es el único de los tres que, sin configuración manual:

1. **Detecta** las columnas sensibles en español.
2. Genera datos **realistas y en español**.
3. Conserva la **integridad referencial** (0 huérfanos) y la **unicidad**.
4. Conserva el **formato** (DNI de 8 dígitos; tarjetas con BIN y Luhn válidos).
5. Funciona en **tres motores**.
