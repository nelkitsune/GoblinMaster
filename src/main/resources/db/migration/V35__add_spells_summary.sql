-- V35__add_spells_summary.sql
-- La entidad Spell mapea la columna `summary`, pero ninguna migracion previa la
-- creaba: con ddl-auto=validate la aplicacion no arrancaba sobre una base nueva.
-- Idempotente: solo agrega la columna si no existe (bases donde se aplico a mano).

SET @sql := (
  SELECT IF(
    EXISTS(
      SELECT 1
      FROM INFORMATION_SCHEMA.COLUMNS
      WHERE TABLE_SCHEMA = DATABASE()
        AND TABLE_NAME = 'spells'
        AND COLUMN_NAME = 'summary'
    ),
    'SELECT 1',
    'ALTER TABLE `spells` ADD COLUMN `summary` VARCHAR(512) NULL AFTER `source`'
  )
);
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;
