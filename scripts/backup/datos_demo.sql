-- Datos de demostración de la BD interna para los workflows (backup en modo demo y diccionario de datos).
-- No contiene contraseñas reales: password_hash es un valor ficticio.
INSERT INTO usuario (username, nombre_completo, password_hash, rol, activo, creado_en, ultimo_acceso) VALUES
  ('admin', 'Administrador del sistema', '$argon2id$demo', 'ADMIN', 1, '2026-09-01 08:00:00', '2026-10-08 09:15:00'),
  ('desarrollador', 'Desarrollador de pruebas', '$argon2id$demo', 'DEVELOPER', 1, '2026-09-01 08:00:00', '2026-10-08 10:02:00'),
  ('auditor', 'Auditor de cumplimiento', '$argon2id$demo', 'AUDITOR', 1, '2026-09-01 08:00:00', '2026-10-07 16:40:00');

INSERT INTO perfil (codigo, nombre, descripcion) VALUES
  ('BANCARIO', 'Bancario', 'Clientes, cuentas, tarjetas y transacciones'),
  ('SALUD', 'Salud', 'Pacientes, historias clínicas y atenciones'),
  ('RETAIL', 'Retail', 'Clientes, pedidos y direcciones de envío');

INSERT INTO perfil_regla (perfil_id, patron, tecnica, prioridad)
SELECT p.id, r.patron, r.tecnica, r.prioridad
FROM perfil p
JOIN (VALUES
  ('BANCARIO', '(?i).*dni.*', 'FPE_DNI', 1),
  ('BANCARIO', '(?i).*tarjeta.*', 'FPE_CARD', 2),
  ('BANCARIO', '(?i).*email.*', 'SUBST_EMAIL', 3),
  ('SALUD', '(?i).*historia.*', 'FPE_DIGITS', 1),
  ('SALUD', '(?i).*diagnostico.*', 'SUBST_TEXT', 2),
  ('RETAIL', '(?i).*direccion.*', 'SUBST_ADDRESS', 1)
) AS r(codigo, patron, tecnica, prioridad) ON r.codigo = p.codigo;

-- 60 ejecuciones repartidas en los últimos 30 días
INSERT INTO ejecucion (usuario, modo, estado, motor_origen, origen, motor_destino, destino, perfil, tablas, filas,
                       columnas_enmascaradas, huerfanos, duracion_ms, filas_por_minuto, inicio, fin, mensaje)
SELECT CASE WHEN g % 3 = 0 THEN 'admin' ELSE 'desarrollador' END,
       CASE WHEN g % 3 = 0 THEN 'EJECUCION' ELSE 'DRY_RUN' END,
       CASE WHEN g % 17 = 0 THEN 'ERROR' ELSE 'COMPLETADO' END,
       (ARRAY['MySQL', 'PostgreSQL', 'SQLite'])[1 + g % 3], 'finantech',
       (ARRAY['MySQL', 'PostgreSQL', 'SQLite'])[1 + g % 3], 'finantech_qa',
       (ARRAY['Bancario', 'Salud', 'Retail'])[1 + g % 3],
       8, CASE WHEN g % 3 = 0 THEN 10500 + g * 10 ELSE 100 END, 21, 0,
       4000 + g * 15, 120000 + g * 500,
       to_char(TIMESTAMP '2026-09-08 09:00:00' + (g / 2) * INTERVAL '1 day' + (g % 2) * INTERVAL '5 hour', 'YYYY-MM-DD HH24:MI:SS'),
       to_char(TIMESTAMP '2026-09-08 09:00:05' + (g / 2) * INTERVAL '1 day' + (g % 2) * INTERVAL '5 hour', 'YYYY-MM-DD HH24:MI:SS'),
       CASE WHEN g % 17 = 0 THEN 'Conexión rechazada por el destino' ELSE NULL END
FROM generate_series(1, 60) AS g;

INSERT INTO ejecucion_detalle (ejecucion_id, tabla, filas, columnas, estado, duracion_ms)
SELECT e.id, t.tabla, e.filas / 8, t.columnas, 'OK', e.duracion_ms / 8
FROM ejecucion e
CROSS JOIN (VALUES
  ('clientes', 'dni, nombres, apellidos, email, telefono, direccion'),
  ('cuentas', 'cliente_dni, numero_cuenta'),
  ('tarjetas', 'numero_tarjeta'),
  ('pacientes', 'dni, nombres, apellidos, historia_clinica')
) AS t(tabla, columnas);

INSERT INTO ejecucion_log (ejecucion_id, linea)
SELECT e.id, 'Ejecución ' || e.id || ' ' || e.estado || ': ' || e.filas || ' filas'
FROM ejecucion e;
