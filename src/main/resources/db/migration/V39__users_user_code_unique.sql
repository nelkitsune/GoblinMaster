-- V39__users_user_code_unique.sql
-- user_code identifica públicamente a cada usuario: debe existir y ser único.
-- 1) Completa los códigos faltantes, 2) regenera duplicados, 3) agrega NOT NULL + UNIQUE.

UPDATE `users`
SET user_code = CONCAT('USR-', UPPER(SUBSTRING(REPLACE(UUID(), '-', ''), 1, 8)))
WHERE user_code IS NULL OR user_code = '';

UPDATE `users`
SET user_code = CONCAT('USR-', UPPER(SUBSTRING(REPLACE(UUID(), '-', ''), 1, 8)))
WHERE id IN (
    SELECT id FROM (
        SELECT u1.id
        FROM users u1
        JOIN users u2 ON u2.user_code = u1.user_code AND u2.id < u1.id
    ) AS duplicated
);

ALTER TABLE `users` MODIFY COLUMN `user_code` VARCHAR(50) NOT NULL;

SET @sql := (SELECT IF(EXISTS(SELECT 1 FROM INFORMATION_SCHEMA.STATISTICS WHERE TABLE_SCHEMA = DATABASE()
    AND TABLE_NAME = 'users' AND INDEX_NAME = 'uq_users_user_code'),
    'SELECT 1', 'CREATE UNIQUE INDEX `uq_users_user_code` ON `users`(`user_code`)'));
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;
