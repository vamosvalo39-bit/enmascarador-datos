-- ==================================================================
-- Benchmark: SQL Server Dynamic Data Masking (DDM) sobre la BD FinanTech
-- Se ejecuta después de 00_finantech_mssql.sql (ver ../ejecutar_benchmark.sh)
-- ==================================================================
SET NOCOUNT ON;
GO

PRINT '=== PASO 1. Reglas de enmascaramiento dinámico (ALTER TABLE ... ADD MASKED) ===';
ALTER TABLE clientes ALTER COLUMN dni ADD MASKED WITH (FUNCTION = 'partial(0,"XXXXXX",2)');
ALTER TABLE clientes ALTER COLUMN nombres ADD MASKED WITH (FUNCTION = 'default()');
ALTER TABLE clientes ALTER COLUMN apellidos ADD MASKED WITH (FUNCTION = 'default()');
ALTER TABLE clientes ALTER COLUMN email ADD MASKED WITH (FUNCTION = 'email()');
ALTER TABLE clientes ALTER COLUMN telefono ADD MASKED WITH (FUNCTION = 'partial(0,"XXXXXX",3)');
ALTER TABLE clientes ALTER COLUMN direccion ADD MASKED WITH (FUNCTION = 'default()');
ALTER TABLE clientes ALTER COLUMN fecha_nacimiento ADD MASKED WITH (FUNCTION = 'default()');
ALTER TABLE cuentas ALTER COLUMN cliente_dni ADD MASKED WITH (FUNCTION = 'partial(0,"XXXXXX",2)');
ALTER TABLE cuentas ALTER COLUMN numero_cuenta ADD MASKED WITH (FUNCTION = 'partial(0,"XXXXXXXXXXXXXXXX",4)');
ALTER TABLE tarjetas ALTER COLUMN numero_tarjeta ADD MASKED WITH (FUNCTION = 'partial(6,"XXXXXX",4)');
ALTER TABLE empleados ALTER COLUMN sueldo ADD MASKED WITH (FUNCTION = 'random(1000, 9999)');
GO
SELECT OBJECT_NAME(object_id) AS tabla, name AS columna, masking_function AS funcion
FROM sys.masked_columns ORDER BY tabla, columna;
GO

-- Usuario de QA / desarrollo sin permiso UNMASK
CREATE USER qa_tester WITHOUT LOGIN;
GRANT SELECT ON SCHEMA::dbo TO qa_tester;
GRANT CREATE TABLE TO qa_tester;
GRANT ALTER ON SCHEMA::dbo TO qa_tester;
GO

PRINT '';
PRINT '=== PASO 2. El administrador (dbo) ve los datos reales ===';
SELECT TOP 5 id, dni, nombres, apellidos, email, telefono FROM clientes ORDER BY id;
GO

PRINT '';
PRINT '=== PASO 3. El usuario de QA ve los datos enmascarados ===';
EXECUTE AS USER = 'qa_tester';
SELECT TOP 5 id, dni, nombres, apellidos, email, telefono, fecha_nacimiento FROM clientes ORDER BY id;
SELECT TOP 3 c.id, c.numero_cuenta, t.numero_tarjeta
FROM cuentas c JOIN tarjetas t ON t.cuenta_id = c.id ORDER BY c.id;
REVERT;
GO

PRINT '';
PRINT '=== PASO 4. Ventaja de DDM: los JOIN siguen funcionando (se enmascara solo la salida) ===';
EXECUTE AS USER = 'qa_tester';
SELECT COUNT(*) AS cuentas_unidas_por_dni
FROM clientes cl JOIN cuentas cu ON cu.cliente_dni = cl.dni;
REVERT;
GO

PRINT '';
PRINT '=== PASO 5. Limitación: inferencia. El usuario de QA reconstruye el DNI real del cliente 1 ===';
PRINT '    (filtrando con WHERE sobre la columna enmascarada, dígito por dígito)';
EXECUTE AS USER = 'qa_tester';
DECLARE @prefijo NVARCHAR(8) = N'', @pos INT = 1, @d INT, @consultas INT = 0;
WHILE @pos <= 8
BEGIN
    SET @d = 0;
    WHILE @d <= 9
    BEGIN
        SET @consultas += 1;
        IF EXISTS (SELECT 1 FROM clientes WHERE id = 1 AND dni LIKE @prefijo + CAST(@d AS NCHAR(1)) + N'%')
        BEGIN
            SET @prefijo += CAST(@d AS NCHAR(1));
            BREAK;
        END
        SET @d += 1;
    END
    SET @pos += 1;
END
SELECT (SELECT dni FROM clientes WHERE id = 1) AS dni_que_ve_qa,
       @prefijo AS dni_reconstruido_por_qa,
       @consultas AS consultas_necesarias;
SELECT COUNT(*) AS empleados_con_sueldo_real_mayor_a_5000 FROM empleados WHERE sueldo > 5000;
REVERT;
SELECT dni AS dni_real_cliente_1 FROM clientes WHERE id = 1;
GO

PRINT '';
PRINT '=== PASO 6. Limitación: copia para desarrollo. QA copia la tabla (SELECT INTO) ===';
EXECUTE AS USER = 'qa_tester';
SELECT * INTO dbo.clientes_copia_qa FROM clientes;
REVERT;
SELECT TOP 5 id, dni, nombres, apellidos, email, fecha_nacimiento FROM clientes_copia_qa ORDER BY id;
SELECT COUNT(*) AS filas,
       COUNT(DISTINCT dni) AS dni_distintos,
       COUNT(DISTINCT email) AS emails_distintos,
       COUNT(DISTINCT nombres) AS nombres_distintos,
       COUNT(DISTINCT fecha_nacimiento) AS fechas_distintas
FROM clientes_copia_qa;
PRINT '    -> La copia queda con valores XXXX: se pierden la unicidad (UNIQUE), el formato y la utilidad para pruebas.';
GO

PRINT '';
PRINT '=== PASO 7. Limitación: el dato real nunca sale de la BD. Basta un GRANT UNMASK ===';
GRANT UNMASK TO qa_tester;
EXECUTE AS USER = 'qa_tester';
SELECT TOP 3 id, dni, nombres, apellidos, email FROM clientes ORDER BY id;
REVERT;
REVOKE UNMASK TO qa_tester;
PRINT '    -> Un backup (.bak) de esta BD también contiene todos los datos reales.';
GO
