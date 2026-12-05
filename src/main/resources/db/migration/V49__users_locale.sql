-- V49__users_locale.sql
-- Idioma preferido de la interfaz, para que la elección se mantenga entre dispositivos.
ALTER TABLE users ADD COLUMN locale CHAR(2) NOT NULL DEFAULT 'es';
ALTER TABLE users ADD CONSTRAINT chk_users_locale CHECK (locale IN ('es', 'en'));
