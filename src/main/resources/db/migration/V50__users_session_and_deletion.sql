-- V50__users_session_and_deletion.sql
-- token_version: cada JWT lleva la versión vigente al emitirse. Al cerrar sesión, cambiar
--   la contraseña o dar de baja la cuenta se incrementa, y los tokens anteriores dejan de valer.
-- created_at: fecha de alta de la cuenta (las cuentas previas quedan con la fecha de la migración).
-- deleted_at: fecha de baja. La cuenta se anonimiza y no se borra la fila, para no romper
--   las referencias del historial (registros de XP, contenido de campañas).
ALTER TABLE users
    ADD COLUMN token_version INT NOT NULL DEFAULT 0,
    ADD COLUMN created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    ADD COLUMN deleted_at DATETIME(6) NULL;
