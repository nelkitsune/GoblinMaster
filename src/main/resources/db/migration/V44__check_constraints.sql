-- V44__check_constraints.sql
-- Reglas de integridad que hasta ahora solo validaba la aplicación.
-- Cada restricción se agrega únicamente si los datos existentes ya la cumplen, para no
-- bloquear el arranque. Si alguna se omite, ver la sección Flyway del README.

-- Nivel de conjuro entre 0 y 9
SET @sql := (SELECT IF(
    EXISTS(SELECT 1 FROM INFORMATION_SCHEMA.TABLE_CONSTRAINTS WHERE TABLE_SCHEMA = DATABASE()
           AND TABLE_NAME = 'spell_class_levels' AND CONSTRAINT_NAME = 'chk_scl_level')
    OR EXISTS(SELECT 1 FROM spell_class_levels WHERE level < 0 OR level > 9),
    'SELECT 1',
    'ALTER TABLE `spell_class_levels` ADD CONSTRAINT `chk_scl_level` CHECK (`level` BETWEEN 0 AND 9)'));
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- Puntos de golpe no negativos
SET @sql := (SELECT IF(
    EXISTS(SELECT 1 FROM INFORMATION_SCHEMA.TABLE_CONSTRAINTS WHERE TABLE_SCHEMA = DATABASE()
           AND TABLE_NAME = 'characters' AND CONSTRAINT_NAME = 'chk_characters_max_hp')
    OR EXISTS(SELECT 1 FROM characters WHERE max_hp < 0),
    'SELECT 1',
    'ALTER TABLE `characters` ADD CONSTRAINT `chk_characters_max_hp` CHECK (`max_hp` >= 0)'));
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- Experiencia no negativa
SET @sql := (SELECT IF(
    EXISTS(SELECT 1 FROM INFORMATION_SCHEMA.TABLE_CONSTRAINTS WHERE TABLE_SCHEMA = DATABASE()
           AND TABLE_NAME = 'session_xp_log' AND CONSTRAINT_NAME = 'chk_xplog_xp')
    OR EXISTS(SELECT 1 FROM session_xp_log WHERE xp_gained < 0),
    'SELECT 1',
    'ALTER TABLE `session_xp_log` ADD CONSTRAINT `chk_xplog_xp` CHECK (`xp_gained` >= 0)'));
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- Un índice de grupo por dote no se repite
SET @sql := (SELECT IF(
    EXISTS(SELECT 1 FROM INFORMATION_SCHEMA.STATISTICS WHERE TABLE_SCHEMA = DATABASE()
           AND TABLE_NAME = 'prereq_groups' AND INDEX_NAME = 'uq_prereq_groups_feat_index')
    OR EXISTS(SELECT 1 FROM prereq_groups GROUP BY feat_id, group_index HAVING COUNT(*) > 1),
    'SELECT 1',
    'CREATE UNIQUE INDEX `uq_prereq_groups_feat_index` ON `prereq_groups`(`feat_id`, `group_index`)'));
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;
