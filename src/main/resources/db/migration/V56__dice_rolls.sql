-- V56__dice_rolls.sql
-- Etapa 4 de la reforma: tiradas de dados calculadas en el backend.
-- Una tirada (dice_rolls) es una operación: individual o grupal. Cada objetivo de la operación
-- tiene su resultado (dice_roll_results). El historial pagina por operación, así un grupo nunca
-- queda partido.
--
-- visibility:
--   PERSONAL: tirada general (sin campaña); solo la ve su autor.
--   PUBLIC:   tirada de campaña que ve toda la mesa.
--   SECRET:   tirada de campaña que solo ve el director. El backend no se la manda a los jugadores.

CREATE TABLE dice_rolls (
    id                 BIGINT AUTO_INCREMENT PRIMARY KEY,
    campaign_id        BIGINT       NULL,
    created_by_user_id BIGINT       NULL,
    kind               VARCHAR(6)   NOT NULL,
    visibility         VARCHAR(8)   NOT NULL,
    label              VARCHAR(120) NULL,
    base_formula       VARCHAR(100) NOT NULL,
    attribute_name     VARCHAR(60)  NULL,
    encounter_round    INT          NULL,
    created_at         DATETIME(6)  NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    CONSTRAINT fk_dr_campaign FOREIGN KEY (campaign_id) REFERENCES campaigns (id) ON DELETE CASCADE,
    CONSTRAINT fk_dr_author FOREIGN KEY (created_by_user_id) REFERENCES users (id) ON DELETE SET NULL,
    CONSTRAINT chk_dr_kind CHECK (kind IN ('SINGLE', 'GROUP')),
    CONSTRAINT chk_dr_visibility CHECK (visibility IN ('PERSONAL', 'PUBLIC', 'SECRET')),
    -- Sin campaña es siempre personal; con campaña, pública o secreta. Las grupales son de campaña.
    CONSTRAINT chk_dr_scope CHECK (
        (campaign_id IS NULL AND visibility = 'PERSONAL' AND kind = 'SINGLE')
        OR (campaign_id IS NOT NULL AND visibility IN ('PUBLIC', 'SECRET'))
    ),
    CONSTRAINT chk_dr_round CHECK (encounter_round IS NULL OR encounter_round >= 1)
);
CREATE INDEX idx_dr_campaign ON dice_rolls (campaign_id, visibility, id);
CREATE INDEX idx_dr_author ON dice_rolls (created_by_user_id, campaign_id, id);

CREATE TABLE dice_roll_results (
    id                BIGINT AUTO_INCREMENT PRIMARY KEY,
    roll_id           BIGINT       NOT NULL,
    position          INT          NOT NULL,
    character_id      BIGINT       NULL,
    -- Copia del nombre al momento de tirar: el historial no cambia si el personaje se renombra o se borra.
    target_name       VARCHAR(100) NULL,
    formula           VARCHAR(400) NOT NULL,
    total             INT          NOT NULL,
    -- Desglose en JSON (dados, descartados, constantes y modificadores con etiqueta).
    breakdown         TEXT         NOT NULL,
    attribute_missing BOOLEAN      NOT NULL DEFAULT FALSE,
    CONSTRAINT fk_drr_roll FOREIGN KEY (roll_id) REFERENCES dice_rolls (id) ON DELETE CASCADE,
    CONSTRAINT fk_drr_character FOREIGN KEY (character_id) REFERENCES characters (id) ON DELETE SET NULL,
    CONSTRAINT uq_drr_position UNIQUE (roll_id, position),
    CONSTRAINT chk_drr_position CHECK (position BETWEEN 0 AND 29)
);
