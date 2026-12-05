-- V41__campaign_single_owner.sql
-- La propiedad de una campaña estaba guardada dos veces (campaigns.owner_id y el rol
-- OWNER en campaign_members) y podía desincronizarse al transferirla.
-- Se normalizan los datos y se garantiza un único OWNER por campaña.

-- 1) Si hay más de un OWNER, se conserva el que coincide con campaigns.owner_id
--    (o el más antiguo) y el resto pasa a PLAYER.
UPDATE campaign_members
SET role = 'PLAYER'
WHERE role = 'OWNER'
  AND id NOT IN (
      SELECT keep_id FROM (
          SELECT COALESCE(MIN(CASE WHEN m.user_id = c.owner_id THEN m.id END), MIN(m.id)) AS keep_id
          FROM campaign_members m
          JOIN campaigns c ON c.id = m.campaign_id
          WHERE m.role = 'OWNER'
          GROUP BY m.campaign_id
      ) AS keepers
  );

-- 2) Campañas sin OWNER: se promueve al usuario de campaigns.owner_id si ya es miembro...
UPDATE campaign_members m
JOIN campaigns c ON c.id = m.campaign_id AND c.owner_id = m.user_id
SET m.role = 'OWNER'
WHERE m.campaign_id IN (
    SELECT campaign_id FROM (
        SELECT c2.id AS campaign_id
        FROM campaigns c2
        WHERE NOT EXISTS (SELECT 1 FROM campaign_members x WHERE x.campaign_id = c2.id AND x.role = 'OWNER')
    ) AS without_owner
);

-- ...o se lo agrega como OWNER si no participaba.
INSERT INTO campaign_members (campaign_id, user_id, role)
SELECT c.id, c.owner_id, 'OWNER'
FROM campaigns c
WHERE NOT EXISTS (SELECT 1 FROM campaign_members x WHERE x.campaign_id = c.id AND x.role = 'OWNER');

-- 3) campaigns.owner_id refleja siempre al miembro OWNER.
UPDATE campaigns c
JOIN campaign_members m ON m.campaign_id = c.id AND m.role = 'OWNER'
SET c.owner_id = m.user_id
WHERE c.owner_id <> m.user_id;

-- 4) Índice único funcional: como máximo un OWNER por campaña (MySQL 8.0.13+).
SET @sql := (SELECT IF(EXISTS(SELECT 1 FROM INFORMATION_SCHEMA.STATISTICS WHERE TABLE_SCHEMA = DATABASE()
    AND TABLE_NAME = 'campaign_members' AND INDEX_NAME = 'uq_cm_single_owner'),
    'SELECT 1',
    'CREATE UNIQUE INDEX `uq_cm_single_owner` ON `campaign_members` ((CASE WHEN `role` = ''OWNER'' THEN `campaign_id` END))'));
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;
