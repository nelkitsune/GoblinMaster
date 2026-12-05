-- V36__characters_created_by.sql
-- Registra quién creó cada personaje. Hasta ahora cualquier usuario podía leer, editar
-- o borrar cualquier personaje; el autor permite aplicar permisos de edición.

SET @sql := (
  SELECT IF(
    EXISTS(SELECT 1 FROM INFORMATION_SCHEMA.COLUMNS
           WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'characters' AND COLUMN_NAME = 'created_by_user_id'),
    'SELECT 1',
    'ALTER TABLE `characters` ADD COLUMN `created_by_user_id` BIGINT NULL AFTER `user_id`'
  )
);
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- Datos existentes: el autor es el dueño de la primera campaña donde participa el
-- personaje; si no está en ninguna, el jugador asignado.
UPDATE `characters` ch
JOIN (
    SELECT cc.character_id, MIN(c.owner_id) AS owner_id
    FROM campaign_characters cc
    JOIN campaigns c ON c.id = cc.campaign_id
    GROUP BY cc.character_id
) src ON src.character_id = ch.id
SET ch.created_by_user_id = src.owner_id
WHERE ch.created_by_user_id IS NULL;

UPDATE `characters`
SET created_by_user_id = user_id
WHERE created_by_user_id IS NULL AND user_id IS NOT NULL;

SET @sql := (
  SELECT IF(
    EXISTS(SELECT 1 FROM INFORMATION_SCHEMA.TABLE_CONSTRAINTS
           WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'characters' AND CONSTRAINT_NAME = 'fk_char_created_by'),
    'SELECT 1',
    'ALTER TABLE `characters` ADD CONSTRAINT `fk_char_created_by` FOREIGN KEY (`created_by_user_id`) REFERENCES `users`(`id`)'
  )
);
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;
