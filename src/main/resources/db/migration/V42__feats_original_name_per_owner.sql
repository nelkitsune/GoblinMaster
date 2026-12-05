-- V42__feats_original_name_per_owner.sql
-- feats.original_name era único en toda la tabla: una dote casera no podía reutilizar
-- el nombre original de una dote oficial. Pasa a ser único por autor
-- (owner_key = 0 para dotes oficiales).

SET @sql := (
  SELECT IF(
    EXISTS(SELECT 1 FROM INFORMATION_SCHEMA.COLUMNS
           WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'feats' AND COLUMN_NAME = 'owner_key'),
    'SELECT 1',
    'ALTER TABLE `feats` ADD COLUMN `owner_key` BIGINT AS (IFNULL(`owner_user_id`, 0)) STORED'
  )
);
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- El índice único original no tenía nombre explícito: se busca por su columna.
SET @old_idx := (
  SELECT s.INDEX_NAME
  FROM INFORMATION_SCHEMA.STATISTICS s
  WHERE s.TABLE_SCHEMA = DATABASE() AND s.TABLE_NAME = 'feats'
    AND s.NON_UNIQUE = 0 AND s.COLUMN_NAME = 'original_name' AND s.INDEX_NAME <> 'uq_feats_original_name_owner'
    AND (SELECT COUNT(*) FROM INFORMATION_SCHEMA.STATISTICS s2
         WHERE s2.TABLE_SCHEMA = s.TABLE_SCHEMA AND s2.TABLE_NAME = s.TABLE_NAME AND s2.INDEX_NAME = s.INDEX_NAME) = 1
  LIMIT 1
);
SET @sql := IF(@old_idx IS NULL, 'SELECT 1', CONCAT('DROP INDEX `', @old_idx, '` ON `feats`'));
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @sql := (SELECT IF(EXISTS(SELECT 1 FROM INFORMATION_SCHEMA.STATISTICS WHERE TABLE_SCHEMA = DATABASE()
    AND TABLE_NAME = 'feats' AND INDEX_NAME = 'uq_feats_original_name_owner'),
    'SELECT 1',
    'CREATE UNIQUE INDEX `uq_feats_original_name_owner` ON `feats`(`original_name`, `owner_key`)'));
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;
