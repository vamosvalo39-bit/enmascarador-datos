-- ==================================================================
-- Benchmark: PostgreSQL Anonymizer (Dalibo) sobre la BD FinanTech
-- Imagen: registry.gitlab.com/dalibo/postgresql_anonymizer:stable
-- Se ejecuta después de cargar docs/sql/finantech_demo_postgresql.sql (ver ../ejecutar_benchmark.sh)
-- ==================================================================
\pset footer off
CREATE EXTENSION IF NOT EXISTS anon CASCADE;
SELECT anon.init() AS init \gset
SELECT extversion AS "Versión de PostgreSQL Anonymizer" FROM pg_extension WHERE extname = 'anon';

\echo
\echo '=== PASO 1. Detección automática de columnas sensibles (anon.detect) ==='
\echo '    Diccionario en_US:'
SELECT DISTINCT table_name::text AS tabla, column_name AS columna, identifiers_category AS categoria
FROM anon.detect('en_US') WHERE table_name::text NOT LIKE '%key' ORDER BY 1, 2;
\echo '    Diccionario fr_FR:'
SELECT DISTINCT table_name::text AS tabla, column_name AS columna, identifiers_category AS categoria
FROM anon.detect('fr_FR') WHERE table_name::text NOT LIKE '%key' ORDER BY 1, 2;
\echo '    -> No detecta dni, nombres, apellidos, telefono, direccion, numero_tarjeta, historia_clinica ni diagnostico'
\echo '       (columnas en español). Además marca los id como account_id (falso positivo).'

\echo
\echo '=== PASO 2. Idioma de los datos falsos ==='
\set ON_ERROR_STOP off
SELECT anon.dummy_first_name_locale('es_ES');
\set ON_ERROR_STOP on
SELECT anon.dummy_first_name() AS nombre, anon.dummy_last_name() AS apellido,
       anon.dummy_street_name() AS direccion
FROM generate_series(1, 3);
\echo '    -> No hay locale en español: los nombres y direcciones salen en inglés.'

\echo
\echo '=== PASO 3. Reglas de enmascaramiento estático (SECURITY LABEL), escritas a mano ==='
SECURITY LABEL FOR anon ON COLUMN clientes.dni       IS 'MASKED WITH FUNCTION anon.random_number_with_format(''########'')';
SECURITY LABEL FOR anon ON COLUMN clientes.nombres   IS 'MASKED WITH FUNCTION anon.dummy_first_name()';
SECURITY LABEL FOR anon ON COLUMN clientes.apellidos IS 'MASKED WITH FUNCTION anon.dummy_last_name()';
SECURITY LABEL FOR anon ON COLUMN clientes.email     IS 'MASKED WITH FUNCTION anon.dummy_free_email()';
SECURITY LABEL FOR anon ON COLUMN clientes.telefono  IS 'MASKED WITH FUNCTION anon.random_phone(''9'')';
SECURITY LABEL FOR anon ON COLUMN clientes.direccion IS 'MASKED WITH FUNCTION anon.dummy_street_name()';
SECURITY LABEL FOR anon ON COLUMN clientes.fecha_nacimiento IS 'MASKED WITH FUNCTION anon.dnoise(fecha_nacimiento, ''180 days'')';
SECURITY LABEL FOR anon ON COLUMN cuentas.cliente_dni   IS 'MASKED WITH FUNCTION anon.random_number_with_format(''########'')';
SECURITY LABEL FOR anon ON COLUMN tarjetas.numero_tarjeta IS 'MASKED WITH FUNCTION anon.dummy_credit_card_number()';
SELECT objname AS columna, label AS regla FROM pg_seclabels WHERE provider = 'anon' AND objtype = 'column' ORDER BY 1;

-- Copia de los valores originales para comparar al final
CREATE TABLE bench_original AS
SELECT c.id, c.dni, c.nombres, c.apellidos, c.email, c.telefono FROM clientes c WHERE c.id <= 5;
CREATE TABLE bench_tarjeta_original AS SELECT id, numero_tarjeta FROM tarjetas;

CREATE OR REPLACE FUNCTION bench_luhn(num text) RETURNS boolean LANGUAGE plpgsql IMMUTABLE AS $$
DECLARE s int := 0; d int; alt boolean := false; c text := regexp_replace(num, '\D', '', 'g');
BEGIN
  FOR i IN REVERSE length(c)..1 LOOP
    d := substr(c, i, 1)::int;
    IF alt THEN d := d * 2; IF d > 9 THEN d := d - 9; END IF; END IF;
    s := s + d; alt := NOT alt;
  END LOOP;
  RETURN s % 10 = 0;
END $$;

-- PostgreSQL Anonymizer no permite enmascarar como superusuario: se usa el rol dueño de las tablas
DO $$ BEGIN
  IF NOT EXISTS (SELECT 1 FROM pg_roles WHERE rolname = 'finantech_dba') THEN CREATE ROLE finantech_dba; END IF;
END $$;
GRANT USAGE ON SCHEMA anon TO finantech_dba;
GRANT SELECT ON ALL TABLES IN SCHEMA anon TO finantech_dba;
DO $$ DECLARE t text; BEGIN
  FOR t IN SELECT tablename FROM pg_tables WHERE schemaname = 'public' LOOP
    EXECUTE format('ALTER TABLE public.%I OWNER TO finantech_dba', t);
  END LOOP;
END $$;
SET ROLE finantech_dba;

\echo
\echo '=== PASO 4a. Enmascarar solo clientes.dni (anon.anonymize_column) con la FK activa ==='
\set ON_ERROR_STOP off
SELECT anon.anonymize_column('clientes', 'dni');
\set ON_ERROR_STOP on
\echo '    -> Falla por la FK cuentas.cliente_dni -> clientes.dni: el DNI nuevo es aleatorio y no se propaga a cuentas.'

\echo
\echo '=== PASO 4b. Enmascarar solo clientes.email, 5 intentos (UNIQUE en email) ==='
DO $$
DECLARE i int; fallos int := 0;
BEGIN
  FOR i IN 1..5 LOOP
    BEGIN
      PERFORM anon.anonymize_column('clientes', 'email');
      RAISE EXCEPTION 'rollback_intento';  -- deshace el intento para repetir sobre los datos originales
    EXCEPTION
      WHEN unique_violation THEN fallos := fallos + 1;
      WHEN raise_exception THEN NULL;
    END;
  END LOOP;
  RAISE NOTICE 'Intentos que fallaron por correo duplicado: % de 5', fallos;
END $$;
\echo '    -> dummy_free_email() elige correos al azar de un conjunto limitado: con 1000 clientes los repite con frecuencia'
\echo '       y viola la restricción UNIQUE.'

\echo
\echo '=== PASO 5. Única salida: quitar la FK y el UNIQUE de email, y enmascarar toda la BD ==='
ALTER TABLE cuentas DROP CONSTRAINT cuentas_cliente_dni_fkey;
ALTER TABLE clientes DROP CONSTRAINT clientes_email_key;
SELECT anon.anonymize_database() AS anonimizado;
SELECT COUNT(*) AS cuentas_total,
       COUNT(*) FILTER (WHERE NOT EXISTS (SELECT 1 FROM clientes cl WHERE cl.dni = cu.cliente_dni)) AS cuentas_huerfanas
FROM cuentas cu;
SELECT COUNT(*) AS clientes, COUNT(DISTINCT email) AS emails_distintos FROM clientes;
\echo '    -> Se pierde la integridad referencial (cuentas huérfanas) y la BD queda sin la restricción UNIQUE en email.'

\echo
\echo '=== PASO 6. Antes y después (5 primeros clientes) ==='
SELECT o.id, o.dni AS dni_antes, c.dni AS dni_despues, o.nombres || ' ' || o.apellidos AS nombre_antes,
       c.nombres || ' ' || c.apellidos AS nombre_despues, c.email AS email_despues, c.telefono AS telefono_despues
FROM bench_original o JOIN clientes c USING (id) ORDER BY o.id;

\echo
\echo '=== PASO 7. Formato de las tarjetas: BIN y dígito Luhn ==='
SELECT COUNT(*) AS tarjetas,
       COUNT(*) FILTER (WHERE bench_luhn(o.numero_tarjeta)) AS luhn_valido_antes,
       COUNT(*) FILTER (WHERE bench_luhn(t.numero_tarjeta)) AS luhn_valido_despues,
       COUNT(*) FILTER (WHERE left(o.numero_tarjeta, 6) = left(t.numero_tarjeta, 6)) AS bin_conservado,
       COUNT(*) FILTER (WHERE length(o.numero_tarjeta) = length(t.numero_tarjeta)) AS longitud_conservada
FROM bench_tarjeta_original o JOIN tarjetas t USING (id);
SELECT o.numero_tarjeta AS tarjeta_antes, t.numero_tarjeta AS tarjeta_despues
FROM bench_tarjeta_original o JOIN tarjetas t USING (id) ORDER BY id LIMIT 3;

\echo
\echo '=== PASO 8. Determinismo: ¿el mismo DNI produce el mismo valor? ==='
SELECT anon.random_number_with_format('########') AS ejecucion_1,
       anon.random_number_with_format('########') AS ejecucion_2;
SELECT anon.hash('32938038') AS hash_determinista, length(anon.hash('32938038')) AS longitud;
\echo '    -> Las funciones aleatorias no son deterministas. anon.hash sí lo es, pero devuelve 64 caracteres'
\echo '       hexadecimales: no cabe en VARCHAR(8) ni parece un DNI. Las funciones pseudo_* solo cubren nombres,'
\echo '       correos, ciudades, empresas e IBAN.'
