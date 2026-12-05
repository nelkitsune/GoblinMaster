-- Constancia de la aceptación de los Términos y la Política de privacidad al registrarse.
-- terms_version: versión (fecha) de los documentos aceptados. Las cuentas previas, y las que crea
-- un ADMIN, quedan en NULL: no hay constancia y se les pedirá aceptar cuando se publiquen.
ALTER TABLE users
    ADD COLUMN terms_accepted_at DATETIME(6) NULL,
    ADD COLUMN terms_version VARCHAR(20) NULL;
