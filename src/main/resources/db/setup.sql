-- =====================================================================
-- GameLab · Ejecutar UNA sola vez como administrador de MySQL:
--     sudo mysql < src/main/resources/db/setup.sql
-- Crea la base de datos y el usuario que usa la aplicación
-- (las tablas y datos los crea la app sola al arrancar).
-- =====================================================================
CREATE DATABASE IF NOT EXISTS gamelab CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
CREATE USER IF NOT EXISTS 'gamelab'@'localhost' IDENTIFIED BY 'CAMBIA_ESTA_CLAVE';
GRANT ALL PRIVILEGES ON gamelab.* TO 'gamelab'@'localhost';
FLUSH PRIVILEGES;
