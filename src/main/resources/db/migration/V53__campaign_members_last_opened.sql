-- V53__campaign_members_last_opened.sql
-- Cuándo abrió cada miembro la campaña por última vez, para el acceso rápido del dashboard
-- ("últimas campañas usadas"). Es un dato personal del miembro: no toca campaigns.updated_at.
ALTER TABLE campaign_members ADD COLUMN last_opened_at DATETIME(6) NULL;
CREATE INDEX idx_cm_user_last_opened ON campaign_members (user_id, last_opened_at);
