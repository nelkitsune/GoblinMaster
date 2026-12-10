-- V54__campaign_encounters.sql
-- Último combate (gestor de iniciativa) de cada campaña, para seguirlo en otra sesión o desde otro
-- dispositivo. Hay como máximo uno por campaña (UNIQUE campaign_id): guardar reemplaza al anterior.
-- Lo gestiona solo el director. El combate sin campaña no se guarda en el backend.
CREATE TABLE campaign_encounters (
    id                 BIGINT AUTO_INCREMENT PRIMARY KEY,
    campaign_id        BIGINT      NOT NULL,
    round_number       INT         NOT NULL DEFAULT 1,
    version            BIGINT      NOT NULL DEFAULT 0,
    updated_at         DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_by_user_id BIGINT      NULL,
    CONSTRAINT uq_ce_campaign UNIQUE (campaign_id),
    CONSTRAINT fk_ce_campaign FOREIGN KEY (campaign_id) REFERENCES campaigns (id),
    CONSTRAINT fk_ce_updated_by FOREIGN KEY (updated_by_user_id) REFERENCES users (id) ON DELETE SET NULL,
    CONSTRAINT chk_ce_round CHECK (round_number BETWEEN 1 AND 100000),
    CONSTRAINT chk_ce_version CHECK (version >= 0)
);

CREATE TABLE campaign_encounter_combatants (
    id              BIGINT AUTO_INCREMENT PRIMARY KEY,
    encounter_id    BIGINT       NOT NULL,
    position        INT          NOT NULL,
    character_id    BIGINT       NULL,
    name            VARCHAR(120) NOT NULL,
    kind            VARCHAR(16)  NOT NULL,
    hp              INT          NOT NULL,
    hp_max          INT          NULL,
    initiative_mod  INT          NOT NULL DEFAULT 0,
    initiative_roll INT          NULL,
    current_turn    BOOLEAN      NOT NULL DEFAULT FALSE,
    defeated        BOOLEAN      NOT NULL DEFAULT FALSE,
    CONSTRAINT fk_cec_encounter FOREIGN KEY (encounter_id) REFERENCES campaign_encounters (id) ON DELETE CASCADE,
    CONSTRAINT fk_cec_character FOREIGN KEY (character_id) REFERENCES characters (id) ON DELETE SET NULL,
    CONSTRAINT uq_cec_position UNIQUE (encounter_id, position),
    CONSTRAINT chk_cec_position CHECK (position BETWEEN 0 AND 99),
    CONSTRAINT chk_cec_kind CHECK (kind IN ('PC', 'NPC_ENEMY', 'NPC_ALLY', 'NPC_NEUTRAL')),
    CONSTRAINT chk_cec_hp CHECK (hp BETWEEN -100000 AND 100000),
    CONSTRAINT chk_cec_hp_max CHECK (hp_max IS NULL OR hp_max BETWEEN 0 AND 100000),
    CONSTRAINT chk_cec_initiative CHECK (initiative_mod BETWEEN -100 AND 100),
    CONSTRAINT chk_cec_roll CHECK (initiative_roll IS NULL OR initiative_roll BETWEEN -200 AND 200)
);
