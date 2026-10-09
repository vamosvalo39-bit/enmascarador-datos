--liquibase formatted sql

--changeset grupo9:001-usuario labels:tablas
--comment: Usuarios de la aplicación (RF001, RF002)
--preconditions onFail:MARK_RAN
--precondition-sql-check expectedResult:0 SELECT COUNT(*) FROM information_schema.tables WHERE table_schema = current_schema() AND table_name = 'usuario'
CREATE TABLE usuario (
    id SERIAL PRIMARY KEY,
    username VARCHAR(50) NOT NULL UNIQUE,
    nombre_completo VARCHAR(120) NOT NULL,
    password_hash VARCHAR(255) NOT NULL,
    rol VARCHAR(20) NOT NULL,
    activo INTEGER NOT NULL DEFAULT 1,
    creado_en VARCHAR(19) NOT NULL,
    ultimo_acceso VARCHAR(19)
);
--rollback DROP TABLE usuario;

--changeset grupo9:002-perfil labels:tablas
--comment: Perfiles de enmascaramiento predefinidos (RF006)
--preconditions onFail:MARK_RAN
--precondition-sql-check expectedResult:0 SELECT COUNT(*) FROM information_schema.tables WHERE table_schema = current_schema() AND table_name = 'perfil'
CREATE TABLE perfil (
    id SERIAL PRIMARY KEY,
    codigo VARCHAR(30) NOT NULL UNIQUE,
    nombre VARCHAR(80) NOT NULL,
    descripcion VARCHAR(400)
);
--rollback DROP TABLE perfil;

--changeset grupo9:003-perfil_regla labels:tablas
--comment: Reglas de cada perfil: patrón de columna y técnica
--preconditions onFail:MARK_RAN
--precondition-sql-check expectedResult:0 SELECT COUNT(*) FROM information_schema.tables WHERE table_schema = current_schema() AND table_name = 'perfil_regla'
CREATE TABLE perfil_regla (
    id SERIAL PRIMARY KEY,
    perfil_id INTEGER NOT NULL REFERENCES perfil(id),
    patron VARCHAR(300) NOT NULL,
    tecnica VARCHAR(30) NOT NULL,
    prioridad INTEGER NOT NULL
);
--rollback DROP TABLE perfil_regla;

--changeset grupo9:004-ejecucion labels:tablas
--comment: Historial de ejecuciones de enmascaramiento (RF014, RF015)
--preconditions onFail:MARK_RAN
--precondition-sql-check expectedResult:0 SELECT COUNT(*) FROM information_schema.tables WHERE table_schema = current_schema() AND table_name = 'ejecucion'
CREATE TABLE ejecucion (
    id SERIAL PRIMARY KEY,
    usuario VARCHAR(50) NOT NULL,
    modo VARCHAR(20) NOT NULL,
    estado VARCHAR(20) NOT NULL,
    motor_origen VARCHAR(20),
    origen VARCHAR(300),
    motor_destino VARCHAR(20),
    destino VARCHAR(300),
    perfil VARCHAR(80),
    tablas INTEGER NOT NULL DEFAULT 0,
    filas BIGINT NOT NULL DEFAULT 0,
    columnas_enmascaradas INTEGER NOT NULL DEFAULT 0,
    huerfanos BIGINT NOT NULL DEFAULT 0,
    duracion_ms BIGINT NOT NULL DEFAULT 0,
    filas_por_minuto BIGINT NOT NULL DEFAULT 0,
    inicio VARCHAR(19) NOT NULL,
    fin VARCHAR(19),
    mensaje VARCHAR(1000)
);
--rollback DROP TABLE ejecucion;

--changeset grupo9:005-ejecucion_detalle labels:tablas
--comment: Resultado por tabla de cada ejecución
--preconditions onFail:MARK_RAN
--precondition-sql-check expectedResult:0 SELECT COUNT(*) FROM information_schema.tables WHERE table_schema = current_schema() AND table_name = 'ejecucion_detalle'
CREATE TABLE ejecucion_detalle (
    id SERIAL PRIMARY KEY,
    ejecucion_id INTEGER NOT NULL REFERENCES ejecucion(id),
    tabla VARCHAR(128) NOT NULL,
    filas BIGINT NOT NULL DEFAULT 0,
    columnas TEXT,
    estado VARCHAR(30) NOT NULL,
    duracion_ms BIGINT NOT NULL DEFAULT 0
);
--rollback DROP TABLE ejecucion_detalle;

--changeset grupo9:006-ejecucion_log labels:tablas
--comment: Líneas del log de cada ejecución (sin datos sensibles ni semilla)
--preconditions onFail:MARK_RAN
--precondition-sql-check expectedResult:0 SELECT COUNT(*) FROM information_schema.tables WHERE table_schema = current_schema() AND table_name = 'ejecucion_log'
CREATE TABLE ejecucion_log (
    id SERIAL PRIMARY KEY,
    ejecucion_id INTEGER NOT NULL REFERENCES ejecucion(id),
    linea VARCHAR(1000) NOT NULL
);
--rollback DROP TABLE ejecucion_log;
