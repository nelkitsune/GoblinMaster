-- V55__character_sheets.sql
-- Etapa 3 de la reforma: personajes genéricos (PJ y PNJ) con ficha, atributos y notas.
-- Se amplía la tabla `characters` (no se duplica) y se mantiene la relación N:M con las campañas:
-- un jugador puede tener varios PJ y estar en varias campañas.

-- 1. Ficha del personaje. Todos los campos son opcionales y valen en todas sus campañas.
ALTER TABLE characters
    ADD COLUMN image_url       VARCHAR(500) NULL,
    ADD COLUMN image_public_id VARCHAR(255) NULL,
    ADD COLUMN description     TEXT         NULL,
    ADD COLUMN race            VARCHAR(80)  NULL,
    ADD COLUMN character_class VARCHAR(80)  NULL,
    ADD COLUMN level           INT          NULL,
    ADD COLUMN affiliation     VARCHAR(120) NULL,
    ADD COLUMN location        VARCHAR(120) NULL,
    ADD COLUMN extra_info      TEXT         NULL,
    ADD COLUMN updated_at      DATETIME(6)  NULL,
    ADD CONSTRAINT chk_characters_level CHECK (level IS NULL OR level BETWEEN 0 AND 100);

-- 2. Visibilidad por campaña. Los vínculos que ya existen quedan visibles (como hasta ahora);
--    los PNJ nuevos se crean ocultos desde el servicio.
ALTER TABLE campaign_characters
    ADD COLUMN visible_to_players BOOLEAN NOT NULL DEFAULT TRUE;

-- 3. Atributos personalizados ("CA: 18", "Lealtad: alta").
--    campaign_id NULL: del personaje, se ve en todas sus campañas.
--    campaign_id con valor: de esa campaña; con dm_only, solo lo ve su director.
CREATE TABLE character_attributes (
    id            BIGINT AUTO_INCREMENT PRIMARY KEY,
    character_id  BIGINT       NOT NULL,
    campaign_id   BIGINT       NULL,
    name          VARCHAR(60)  NOT NULL,
    value         VARCHAR(500) NOT NULL,
    value_type    VARCHAR(10)  NOT NULL,
    display_order INT          NOT NULL DEFAULT 0,
    dm_only       BOOLEAN      NOT NULL DEFAULT FALSE,
    created_at    DATETIME(6)  NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at    DATETIME(6)  NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    CONSTRAINT fk_ca_character FOREIGN KEY (character_id) REFERENCES characters (id) ON DELETE CASCADE,
    CONSTRAINT fk_ca_campaign FOREIGN KEY (campaign_id) REFERENCES campaigns (id) ON DELETE CASCADE,
    CONSTRAINT chk_ca_value_type CHECK (value_type IN ('TEXT', 'NUMBER', 'BOOLEAN')),
    CONSTRAINT chk_ca_dm_only_scope CHECK (dm_only = FALSE OR campaign_id IS NOT NULL),
    CONSTRAINT chk_ca_order CHECK (display_order BETWEEN 0 AND 10000)
);
CREATE INDEX idx_ca_character_campaign ON character_attributes (character_id, campaign_id);

-- 4. Notas de un personaje dentro de una campaña.
--    DM_PRIVATE: solo el director · SHARED: toda la mesa · PERSONAL: solo el autor ·
--    PLAYERS: solo los jugadores (sin el director) · PLAYER_DM: el autor, el director y el jugador del PJ.
CREATE TABLE character_notes (
    id             BIGINT AUTO_INCREMENT PRIMARY KEY,
    campaign_id    BIGINT       NOT NULL,
    character_id   BIGINT       NOT NULL,
    author_user_id BIGINT       NULL,
    title          VARCHAR(150) NOT NULL,
    content        TEXT         NOT NULL,
    visibility     VARCHAR(12)  NOT NULL,
    created_at     DATETIME(6)  NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at     DATETIME(6)  NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    CONSTRAINT fk_cn_campaign FOREIGN KEY (campaign_id) REFERENCES campaigns (id) ON DELETE CASCADE,
    CONSTRAINT fk_cn_character FOREIGN KEY (character_id) REFERENCES characters (id) ON DELETE CASCADE,
    CONSTRAINT fk_cn_author FOREIGN KEY (author_user_id) REFERENCES users (id) ON DELETE SET NULL,
    CONSTRAINT chk_cn_visibility CHECK (visibility IN ('DM_PRIVATE', 'SHARED', 'PERSONAL', 'PLAYERS', 'PLAYER_DM'))
);
CREATE INDEX idx_cn_campaign_character ON character_notes (campaign_id, character_id, created_at);
