-- V46__drop_legacy_text_columns.sql
-- Borra las columnas de texto que V45 copió a las tablas *_translations.
-- Los índices que solo cubrían esas columnas se borran junto con ellas (MySQL los elimina
-- al quitar su última columna). Los índices compuestos que se reducirían a otra columna se
-- borran antes, a mano.

-- ---------- Conjuros ----------
ALTER TABLE spells
    DROP COLUMN name,
    DROP COLUMN original_name,
    DROP COLUMN casting_time,
    DROP COLUMN range_text,
    DROP COLUMN area_text,
    DROP COLUMN duration_text,
    DROP COLUMN saving_throw,
    DROP COLUMN target,
    DROP COLUMN material_desc,
    DROP COLUMN focus_desc,
    DROP COLUMN divine_focus_desc,
    DROP COLUMN summary,
    DROP COLUMN description,
    DROP COLUMN source;

-- ---------- Dotes ----------
-- uq_feats_original_name_owner (original_name, owner_key) quedaría como un índice único
-- sobre owner_key solo, que permitiría una única dote casera por usuario. Se borra primero.
SET @sql := (SELECT IF(
    EXISTS(SELECT 1 FROM INFORMATION_SCHEMA.STATISTICS WHERE TABLE_SCHEMA = DATABASE()
           AND TABLE_NAME = 'feats' AND INDEX_NAME = 'uq_feats_original_name_owner'),
    'DROP INDEX `uq_feats_original_name_owner` ON `feats`', 'SELECT 1'));
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- idx_feats_tipo_name (tipo, name) se reduciría a (tipo); se reemplaza por un índice explícito.
SET @sql := (SELECT IF(
    EXISTS(SELECT 1 FROM INFORMATION_SCHEMA.STATISTICS WHERE TABLE_SCHEMA = DATABASE()
           AND TABLE_NAME = 'feats' AND INDEX_NAME = 'idx_feats_tipo_name'),
    'DROP INDEX `idx_feats_tipo_name` ON `feats`', 'SELECT 1'));
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @sql := (SELECT IF(
    EXISTS(SELECT 1 FROM INFORMATION_SCHEMA.COLUMNS WHERE TABLE_SCHEMA = DATABASE()
           AND TABLE_NAME = 'feats' AND COLUMN_NAME = 'owner_key'),
    'ALTER TABLE `feats` DROP COLUMN `owner_key`', 'SELECT 1'));
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

ALTER TABLE feats
    DROP COLUMN name,
    DROP COLUMN original_name,
    DROP COLUMN descripcion,
    DROP COLUMN Benefit,
    DROP COLUMN Special,
    DROP COLUMN normal,
    DROP COLUMN source;

CREATE INDEX idx_feats_tipo ON feats(tipo);

-- ---------- Reglas ----------
ALTER TABLE rules
    DROP COLUMN name,
    DROP COLUMN original_name,
    DROP COLUMN description,
    DROP COLUMN books,
    DROP COLUMN pages;
