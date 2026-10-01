-- BD destino para los datos enmascarados y permisos del usuario de la aplicación
CREATE DATABASE IF NOT EXISTS finantech_qa CHARACTER SET utf8mb4;
GRANT ALL PRIVILEGES ON finantech_qa.* TO 'enmascarador'@'%';
-- Usuario de solo lectura para la BD origen (buena práctica: el enmascarador solo necesita SELECT)
CREATE USER IF NOT EXISTS 'lector'@'%' IDENTIFIED BY 'lector2026';
GRANT SELECT ON finantech.* TO 'lector'@'%';
FLUSH PRIVILEGES;
