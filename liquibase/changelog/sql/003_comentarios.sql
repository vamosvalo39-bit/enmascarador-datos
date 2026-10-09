--liquibase formatted sql

--changeset grupo9:020-comentarios labels:documentacion runOnChange:true
--comment: Descripción de tablas y columnas; el workflow de documentación genera el diccionario de datos a partir de ellas
COMMENT ON TABLE usuario IS 'Usuarios de la aplicación con su rol (RF001, RF002)';
COMMENT ON COLUMN usuario.id IS 'Identificador del usuario';
COMMENT ON COLUMN usuario.username IS 'Nombre de inicio de sesión, único';
COMMENT ON COLUMN usuario.nombre_completo IS 'Nombre completo del usuario';
COMMENT ON COLUMN usuario.password_hash IS 'Hash Argon2 de la contraseña (Password4j); nunca la contraseña en claro';
COMMENT ON COLUMN usuario.rol IS 'Rol RBAC: ADMIN, DEVELOPER o AUDITOR (RN08)';
COMMENT ON COLUMN usuario.activo IS '1 = activo, 0 = deshabilitado';
COMMENT ON COLUMN usuario.creado_en IS 'Fecha y hora de creación (yyyy-MM-dd HH:mm:ss)';
COMMENT ON COLUMN usuario.ultimo_acceso IS 'Fecha y hora del último inicio de sesión';

COMMENT ON TABLE perfil IS 'Perfiles de enmascaramiento predefinidos: Bancario, Salud y Retail (RF006)';
COMMENT ON COLUMN perfil.id IS 'Identificador del perfil';
COMMENT ON COLUMN perfil.codigo IS 'Código único del perfil (BANCARIO, SALUD, RETAIL)';
COMMENT ON COLUMN perfil.nombre IS 'Nombre visible del perfil';
COMMENT ON COLUMN perfil.descripcion IS 'Descripción del rubro al que aplica';

COMMENT ON TABLE perfil_regla IS 'Reglas de un perfil: qué técnica aplicar a las columnas que coinciden con un patrón';
COMMENT ON COLUMN perfil_regla.id IS 'Identificador de la regla';
COMMENT ON COLUMN perfil_regla.perfil_id IS 'Perfil al que pertenece (FK a perfil.id)';
COMMENT ON COLUMN perfil_regla.patron IS 'Expresión regular sobre el nombre de la columna';
COMMENT ON COLUMN perfil_regla.tecnica IS 'Técnica de enmascaramiento (enum Technique)';
COMMENT ON COLUMN perfil_regla.prioridad IS 'Orden de evaluación: menor número, mayor prioridad';

COMMENT ON TABLE ejecucion IS 'Historial de ejecuciones (Dry Run y definitivas) para auditoría (RF014, RF015)';
COMMENT ON COLUMN ejecucion.id IS 'Identificador de la ejecución';
COMMENT ON COLUMN ejecucion.usuario IS 'Username de quien lanzó la ejecución';
COMMENT ON COLUMN ejecucion.modo IS 'DRY_RUN (simulación) o EJECUCION (definitiva)';
COMMENT ON COLUMN ejecucion.estado IS 'Estado final: COMPLETADO, ERROR, CANCELADO, etc.';
COMMENT ON COLUMN ejecucion.motor_origen IS 'Motor de la BD origen (MySQL, PostgreSQL, SQLite)';
COMMENT ON COLUMN ejecucion.origen IS 'Descripción de la BD origen sin credenciales';
COMMENT ON COLUMN ejecucion.motor_destino IS 'Motor de la BD destino';
COMMENT ON COLUMN ejecucion.destino IS 'Descripción de la BD destino sin credenciales';
COMMENT ON COLUMN ejecucion.perfil IS 'Perfil de enmascaramiento usado';
COMMENT ON COLUMN ejecucion.tablas IS 'Número de tablas procesadas';
COMMENT ON COLUMN ejecucion.filas IS 'Número de filas procesadas';
COMMENT ON COLUMN ejecucion.columnas_enmascaradas IS 'Número de columnas enmascaradas';
COMMENT ON COLUMN ejecucion.huerfanos IS 'Registros huérfanos encontrados al verificar las FK en el destino (meta: 0, RNF005)';
COMMENT ON COLUMN ejecucion.duracion_ms IS 'Duración total en milisegundos';
COMMENT ON COLUMN ejecucion.filas_por_minuto IS 'Rendimiento: filas procesadas por minuto';
COMMENT ON COLUMN ejecucion.inicio IS 'Fecha y hora de inicio (yyyy-MM-dd HH:mm:ss)';
COMMENT ON COLUMN ejecucion.fin IS 'Fecha y hora de fin';
COMMENT ON COLUMN ejecucion.mensaje IS 'Mensaje de error o resumen';

COMMENT ON TABLE ejecucion_detalle IS 'Resultado por tabla de cada ejecución';
COMMENT ON COLUMN ejecucion_detalle.id IS 'Identificador del detalle';
COMMENT ON COLUMN ejecucion_detalle.ejecucion_id IS 'Ejecución a la que pertenece (FK a ejecucion.id)';
COMMENT ON COLUMN ejecucion_detalle.tabla IS 'Nombre de la tabla procesada';
COMMENT ON COLUMN ejecucion_detalle.filas IS 'Filas procesadas en la tabla';
COMMENT ON COLUMN ejecucion_detalle.columnas IS 'Columnas enmascaradas y técnica aplicada';
COMMENT ON COLUMN ejecucion_detalle.estado IS 'Estado de la tabla (OK, ERROR, OMITIDA)';
COMMENT ON COLUMN ejecucion_detalle.duracion_ms IS 'Duración en milisegundos';

COMMENT ON TABLE ejecucion_log IS 'Líneas del log de una ejecución; nunca contiene datos sensibles ni la semilla';
COMMENT ON COLUMN ejecucion_log.id IS 'Identificador de la línea';
COMMENT ON COLUMN ejecucion_log.ejecucion_id IS 'Ejecución a la que pertenece (FK a ejecucion.id)';
COMMENT ON COLUMN ejecucion_log.linea IS 'Texto de la línea del log';
--rollback SELECT 1;
