-- V37__drop_duplicate_indexes.sql
-- Elimina índices repetidos creados por migraciones anteriores. Cada columna sigue
-- cubierta por otro índice equivalente (anotado al lado), incluidas las claves foráneas.
-- Idempotente: solo borra el índice si existe.

-- campaign_members(campaign_id, user_id): se conserva uq_cm
SET @sql := (SELECT IF(EXISTS(SELECT 1 FROM INFORMATION_SCHEMA.STATISTICS WHERE TABLE_SCHEMA = DATABASE()
    AND TABLE_NAME = 'campaign_members' AND INDEX_NAME = 'uq_campaign_members_campaign_user'),
    'DROP INDEX `uq_campaign_members_campaign_user` ON `campaign_members`', 'SELECT 1'));
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @sql := (SELECT IF(EXISTS(SELECT 1 FROM INFORMATION_SCHEMA.STATISTICS WHERE TABLE_SCHEMA = DATABASE()
    AND TABLE_NAME = 'campaign_members' AND INDEX_NAME = 'idx_campaign_members_campaign_user'),
    'DROP INDEX `idx_campaign_members_campaign_user` ON `campaign_members`', 'SELECT 1'));
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- campaign_members(user_id): se conserva ix_cm_user
SET @sql := (SELECT IF(EXISTS(SELECT 1 FROM INFORMATION_SCHEMA.STATISTICS WHERE TABLE_SCHEMA = DATABASE()
    AND TABLE_NAME = 'campaign_members' AND INDEX_NAME = 'idx_campaign_members_user_id'),
    'DROP INDEX `idx_campaign_members_user_id` ON `campaign_members`', 'SELECT 1'));
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- campaigns(active): se conserva ix_campaigns_active
SET @sql := (SELECT IF(EXISTS(SELECT 1 FROM INFORMATION_SCHEMA.STATISTICS WHERE TABLE_SCHEMA = DATABASE()
    AND TABLE_NAME = 'campaigns' AND INDEX_NAME = 'idx_campaigns_active'),
    'DROP INDEX `idx_campaigns_active` ON `campaigns`', 'SELECT 1'));
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- campaign_spells(campaign_id): cubierto por uq_campaign_spell (campaign_id, spell_id)
SET @sql := (SELECT IF(EXISTS(SELECT 1 FROM INFORMATION_SCHEMA.STATISTICS WHERE TABLE_SCHEMA = DATABASE()
    AND TABLE_NAME = 'campaign_spells' AND INDEX_NAME = 'ix_cs_campaign'),
    'DROP INDEX `ix_cs_campaign` ON `campaign_spells`', 'SELECT 1'));
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- campaign_feats(campaign_id): cubierto por uq_campaign_feat (campaign_id, feat_id)
SET @sql := (SELECT IF(EXISTS(SELECT 1 FROM INFORMATION_SCHEMA.STATISTICS WHERE TABLE_SCHEMA = DATABASE()
    AND TABLE_NAME = 'campaign_feats' AND INDEX_NAME = 'ix_cf_campaign'),
    'DROP INDEX `ix_cf_campaign` ON `campaign_feats`', 'SELECT 1'));
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- spell_subschools(school_id): cubierto por uq_subschools_school_name (school_id, name)
SET @sql := (SELECT IF(EXISTS(SELECT 1 FROM INFORMATION_SCHEMA.STATISTICS WHERE TABLE_SCHEMA = DATABASE()
    AND TABLE_NAME = 'spell_subschools' AND INDEX_NAME = 'idx_subschools_school'),
    'DROP INDEX `idx_subschools_school` ON `spell_subschools`', 'SELECT 1'));
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;
