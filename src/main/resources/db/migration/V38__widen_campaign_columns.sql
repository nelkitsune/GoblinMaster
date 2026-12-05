-- V38__widen_campaign_columns.sql
-- Alinea campaigns con la entidad JPA. Solo amplía columnas: no se pierden datos.
--  * image_url: las URL de Cloudinary pueden superar 255 caracteres.
--  * game_system / setting: la API acepta hasta 120 caracteres.
--  * updated_at: V16 había reducido la precisión a segundos.

ALTER TABLE `campaigns`
    MODIFY COLUMN `image_url`   VARCHAR(500) NULL,
    MODIFY COLUMN `game_system` VARCHAR(120) NULL,
    MODIFY COLUMN `setting`     VARCHAR(120) NULL,
    MODIFY COLUMN `updated_at`  TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6);
