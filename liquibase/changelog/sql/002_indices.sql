--liquibase formatted sql

--changeset grupo9:010-idx-ejecucion-usuario labels:indices
--comment: Filtro del historial por usuario (AuditExecutionLogDAO.search)
CREATE INDEX IF NOT EXISTS idx_ejecucion_usuario ON ejecucion (usuario);
--rollback DROP INDEX IF EXISTS idx_ejecucion_usuario;

--changeset grupo9:011-idx-ejecucion-modo-estado labels:indices
--comment: Filtro del historial por modo (DRY_RUN / EJECUCION) y estado
CREATE INDEX IF NOT EXISTS idx_ejecucion_modo_estado ON ejecucion (modo, estado);
--rollback DROP INDEX IF EXISTS idx_ejecucion_modo_estado;

--changeset grupo9:012-idx-ejecucion-inicio labels:indices
--comment: Agrupación por fecha en el dashboard de utilización
CREATE INDEX IF NOT EXISTS idx_ejecucion_inicio ON ejecucion (inicio);
--rollback DROP INDEX IF EXISTS idx_ejecucion_inicio;

--changeset grupo9:013-idx-detalle-ejecucion labels:indices
--comment: Detalle por tabla de una ejecución (FK sin índice automático en PostgreSQL)
CREATE INDEX IF NOT EXISTS idx_ejecucion_detalle_ejecucion ON ejecucion_detalle (ejecucion_id);
--rollback DROP INDEX IF EXISTS idx_ejecucion_detalle_ejecucion;

--changeset grupo9:014-idx-log-ejecucion labels:indices
--comment: Log de una ejecución
CREATE INDEX IF NOT EXISTS idx_ejecucion_log_ejecucion ON ejecucion_log (ejecucion_id);
--rollback DROP INDEX IF EXISTS idx_ejecucion_log_ejecucion;

--changeset grupo9:015-idx-regla-perfil labels:indices
--comment: Reglas de un perfil ordenadas por prioridad
CREATE INDEX IF NOT EXISTS idx_perfil_regla_perfil ON perfil_regla (perfil_id, prioridad);
--rollback DROP INDEX IF EXISTS idx_perfil_regla_perfil;

--changeset grupo9:016-chk-usuario-rol labels:restricciones
--comment: RN08: solo existen tres roles
ALTER TABLE usuario ADD CONSTRAINT chk_usuario_rol CHECK (rol IN ('ADMIN', 'DEVELOPER', 'AUDITOR'));
--rollback ALTER TABLE usuario DROP CONSTRAINT chk_usuario_rol;

--changeset grupo9:017-chk-ejecucion-modo labels:restricciones
--comment: Una ejecución es una simulación (Dry Run) o una ejecución definitiva
ALTER TABLE ejecucion ADD CONSTRAINT chk_ejecucion_modo CHECK (modo IN ('DRY_RUN', 'EJECUCION'));
--rollback ALTER TABLE ejecucion DROP CONSTRAINT chk_ejecucion_modo;
