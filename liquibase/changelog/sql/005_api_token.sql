--liquibase formatted sql

--changeset grupo9:040-api-token labels:tablas
--comment: Tokens de acceso personales para la API REST (extensión de VS Code, CLI y agentes)
--preconditions onFail:MARK_RAN
--precondition-sql-check expectedResult:0 SELECT COUNT(*) FROM information_schema.tables WHERE table_schema = current_schema() AND table_name = 'api_token'
CREATE TABLE api_token (
    id SERIAL PRIMARY KEY,
    usuario VARCHAR(50) NOT NULL,
    nombre VARCHAR(80) NOT NULL,
    prefijo VARCHAR(12) NOT NULL,
    token_hash VARCHAR(64) NOT NULL UNIQUE,
    creado_en VARCHAR(19) NOT NULL,
    ultimo_uso VARCHAR(19)
);
--rollback DROP TABLE api_token;

--changeset grupo9:041-idx-api-token-usuario labels:indices
--comment: Listado de tokens de un usuario en «Mi cuenta»
CREATE INDEX IF NOT EXISTS idx_api_token_usuario ON api_token (usuario);
--rollback DROP INDEX IF EXISTS idx_api_token_usuario;

--changeset grupo9:042-comentarios-api-token labels:documentacion runOnChange:true
--comment: Descripción de la tabla api_token para el diccionario de datos
COMMENT ON TABLE api_token IS 'Tokens de acceso personales para la API REST (extensión de VS Code, CLI y agentes); solo se guarda el hash';
COMMENT ON COLUMN api_token.id IS 'Identificador del token';
COMMENT ON COLUMN api_token.usuario IS 'Username dueño del token; la API actúa con su rol';
COMMENT ON COLUMN api_token.nombre IS 'Nombre descriptivo (p. ej. «VS Code laptop»)';
COMMENT ON COLUMN api_token.prefijo IS 'Primeros caracteres del token para reconocerlo sin revelarlo';
COMMENT ON COLUMN api_token.token_hash IS 'SHA-256 del token; el token en claro solo se muestra una vez al crearlo';
COMMENT ON COLUMN api_token.creado_en IS 'Fecha y hora de creación';
COMMENT ON COLUMN api_token.ultimo_uso IS 'Fecha y hora del último uso en la API';
--rollback SELECT 1;
