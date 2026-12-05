-- V43__query_indexes.sql
-- Índices para las consultas frecuentes:
--  * conjuros por clase y nivel (listado por clase)
--  * dotes por tipo y por nombre (filtro y orden del listado)
--  * personajes por jugador

SET @sql := (SELECT IF(EXISTS(SELECT 1 FROM INFORMATION_SCHEMA.STATISTICS WHERE TABLE_SCHEMA = DATABASE()
    AND TABLE_NAME = 'spell_class_levels' AND INDEX_NAME = 'idx_scl_class_level'),
    'SELECT 1', 'CREATE INDEX `idx_scl_class_level` ON `spell_class_levels`(`class_id`, `level`)'));
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @sql := (SELECT IF(EXISTS(SELECT 1 FROM INFORMATION_SCHEMA.STATISTICS WHERE TABLE_SCHEMA = DATABASE()
    AND TABLE_NAME = 'feats' AND INDEX_NAME = 'idx_feats_tipo_name'),
    'SELECT 1', 'CREATE INDEX `idx_feats_tipo_name` ON `feats`(`tipo`, `name`)'));
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @sql := (SELECT IF(EXISTS(SELECT 1 FROM INFORMATION_SCHEMA.STATISTICS WHERE TABLE_SCHEMA = DATABASE()
    AND TABLE_NAME = 'feats' AND INDEX_NAME = 'idx_feats_name'),
    'SELECT 1', 'CREATE INDEX `idx_feats_name` ON `feats`(`name`)'));
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @sql := (SELECT IF(EXISTS(SELECT 1 FROM INFORMATION_SCHEMA.STATISTICS WHERE TABLE_SCHEMA = DATABASE()
    AND TABLE_NAME = 'characters' AND INDEX_NAME = 'idx_characters_user_deleted'),
    'SELECT 1', 'CREATE INDEX `idx_characters_user_deleted` ON `characters`(`user_id`, `deleted_at`)'));
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;
