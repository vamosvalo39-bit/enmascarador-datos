-- Catálogo de la BD interna en JSON (tablas, columnas, claves, índices, vistas) para generar_docs.py
SELECT json_build_object(
  'tablas', (
    SELECT json_agg(t ORDER BY t.nombre) FROM (
      SELECT c.relname AS nombre,
             obj_description(c.oid, 'pg_class') AS comentario,
             (SELECT json_agg(json_build_object(
                       'nombre', a.attname,
                       'tipo', format_type(a.atttypid, a.atttypmod),
                       'nulo', NOT a.attnotnull,
                       'defecto', pg_get_expr(d.adbin, d.adrelid),
                       'comentario', col_description(c.oid, a.attnum),
                       'pk', EXISTS (SELECT 1 FROM pg_constraint k
                                     WHERE k.conrelid = c.oid AND k.contype = 'p' AND a.attnum = ANY (k.conkey)),
                       'uq', EXISTS (SELECT 1 FROM pg_constraint k
                                     WHERE k.conrelid = c.oid AND k.contype = 'u' AND a.attnum = ANY (k.conkey)),
                       'fk', (SELECT r.relname || '.' || ra.attname
                              FROM pg_constraint k
                              JOIN pg_class r ON r.oid = k.confrelid
                              JOIN pg_attribute ra ON ra.attrelid = r.oid AND ra.attnum = k.confkey[1]
                              WHERE k.conrelid = c.oid AND k.contype = 'f' AND a.attnum = k.conkey[1]
                              LIMIT 1))
                     ORDER BY a.attnum)
              FROM pg_attribute a
              LEFT JOIN pg_attrdef d ON d.adrelid = a.attrelid AND d.adnum = a.attnum
              WHERE a.attrelid = c.oid AND a.attnum > 0 AND NOT a.attisdropped) AS columnas,
             (SELECT json_agg(pg_get_constraintdef(k.oid) ORDER BY k.conname)
              FROM pg_constraint k WHERE k.conrelid = c.oid AND k.contype = 'c') AS checks,
             (SELECT json_agg(i.indexdef ORDER BY i.indexname)
              FROM pg_indexes i WHERE i.schemaname = 'public' AND i.tablename = c.relname) AS indices
      FROM pg_class c
      JOIN pg_namespace n ON n.oid = c.relnamespace
      WHERE n.nspname = 'public' AND c.relkind = 'r' AND c.relname NOT LIKE 'databasechangelog%'
    ) t),
  'vistas', (
    SELECT json_agg(json_build_object('nombre', c.relname, 'comentario', obj_description(c.oid, 'pg_class'))
                    ORDER BY c.relname)
    FROM pg_class c
    JOIN pg_namespace n ON n.oid = c.relnamespace
    WHERE n.nspname = 'public' AND c.relkind = 'v')
);
