--liquibase formatted sql

--changeset grupo9:030-v-uso-diario labels:vistas runOnChange:true
--comment: Utilización del producto por día (dashboard)
CREATE OR REPLACE VIEW v_uso_diario AS
SELECT SUBSTRING(inicio, 1, 10)                                AS fecha,
       COUNT(*)                                                AS ejecuciones,
       SUM(CASE WHEN modo = 'DRY_RUN' THEN 1 ELSE 0 END)       AS dry_runs,
       SUM(CASE WHEN modo = 'EJECUCION' THEN 1 ELSE 0 END)     AS definitivas,
       SUM(CASE WHEN estado = 'ERROR' THEN 1 ELSE 0 END)       AS con_error,
       COALESCE(SUM(filas), 0)                                 AS filas,
       COUNT(DISTINCT usuario)                                 AS usuarios_activos
FROM ejecucion
GROUP BY SUBSTRING(inicio, 1, 10);
COMMENT ON VIEW v_uso_diario IS 'Utilización del producto por día: ejecuciones, Dry Run, definitivas, errores, filas y usuarios activos';
--rollback DROP VIEW IF EXISTS v_uso_diario;

--changeset grupo9:031-v-uso-por-usuario labels:vistas runOnChange:true
--comment: Utilización del producto por usuario y rol (dashboard)
CREATE OR REPLACE VIEW v_uso_por_usuario AS
SELECT u.username,
       u.rol,
       COUNT(e.id)                  AS ejecuciones,
       COALESCE(SUM(e.filas), 0)    AS filas,
       MAX(e.inicio)                AS ultima_ejecucion,
       u.ultimo_acceso
FROM usuario u
LEFT JOIN ejecucion e ON e.usuario = u.username
GROUP BY u.username, u.rol, u.ultimo_acceso;
COMMENT ON VIEW v_uso_por_usuario IS 'Utilización del producto por usuario y rol';
--rollback DROP VIEW IF EXISTS v_uso_por_usuario;

--changeset grupo9:032-v-calidad labels:vistas runOnChange:true
--comment: Indicadores de calidad de las ejecuciones definitivas (objetivos medibles: 0 huérfanos, filas por minuto)
CREATE OR REPLACE VIEW v_indicadores_calidad AS
SELECT COUNT(*)                                             AS ejecuciones_definitivas,
       COALESCE(SUM(filas), 0)                              AS filas_enmascaradas,
       COALESCE(SUM(huerfanos), 0)                          AS huerfanos_totales,
       COALESCE(ROUND(AVG(filas_por_minuto)), 0)            AS filas_por_minuto_promedio,
       SUM(CASE WHEN estado = 'COMPLETADO' THEN 1 ELSE 0 END) AS completadas
FROM ejecucion
WHERE modo = 'EJECUCION';
COMMENT ON VIEW v_indicadores_calidad IS 'Indicadores de los objetivos medibles: huérfanos (meta 0) y filas por minuto';
--rollback DROP VIEW IF EXISTS v_indicadores_calidad;
