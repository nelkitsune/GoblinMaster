-- V45__content_translations.sql
-- Contenido bilingüe (es / en). Los textos de conjuros, dotes y reglas pasan a tablas
-- <entidad>_translations, con una fila por idioma. La tabla base conserva solo los datos
-- que no dependen del idioma. Las columnas viejas se borran en V46.
--
-- external_id guarda el identificador de la fuente de importación (el _id de Foundry VTT)
-- y permite reimportar sin duplicar.

-- ---------- Conjuros ----------
CREATE TABLE spell_translations (
    spell_id          BIGINT       NOT NULL,
    locale            CHAR(2)      NOT NULL,
    name              VARCHAR(256) NOT NULL,
    casting_time      VARCHAR(128),
    range_text        VARCHAR(255),
    area_text         VARCHAR(255),
    duration_text     VARCHAR(255),
    saving_throw      VARCHAR(255),
    target            VARCHAR(512),
    material_desc     VARCHAR(1024),
    focus_desc        VARCHAR(1024),
    divine_focus_desc VARCHAR(1024),
    summary           VARCHAR(512),
    description       LONGTEXT,
    source            VARCHAR(255),
    PRIMARY KEY (spell_id, locale),
    CONSTRAINT fk_spell_tr_spell FOREIGN KEY (spell_id) REFERENCES spells(id) ON DELETE CASCADE,
    CONSTRAINT chk_spell_tr_locale CHECK (locale IN ('es', 'en'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE INDEX idx_spell_tr_locale_name ON spell_translations(locale, name);

INSERT INTO spell_translations (spell_id, locale, name, casting_time, range_text, area_text, duration_text,
                                saving_throw, target, material_desc, focus_desc, divine_focus_desc,
                                summary, description, source)
SELECT id, 'es', name, casting_time, range_text, area_text, duration_text, saving_throw, target,
       material_desc, focus_desc, divine_focus_desc, summary, description, source
FROM spells;

INSERT INTO spell_translations (spell_id, locale, name)
SELECT id, 'en', original_name
FROM spells
WHERE original_name IS NOT NULL AND TRIM(original_name) <> '' AND original_name <> name;

ALTER TABLE spells ADD COLUMN external_id VARCHAR(64) NULL;
CREATE UNIQUE INDEX uq_spells_external_id ON spells(external_id);

-- ---------- Dotes ----------
CREATE TABLE feat_translations (
    feat_id            BIGINT       NOT NULL,
    locale             CHAR(2)      NOT NULL,
    name               VARCHAR(255) NOT NULL,
    description        TEXT,
    prerequisites_text TEXT,
    benefit            TEXT,
    normal             TEXT,
    special            TEXT,
    source             VARCHAR(255),
    PRIMARY KEY (feat_id, locale),
    CONSTRAINT fk_feat_tr_feat FOREIGN KEY (feat_id) REFERENCES feats(id) ON DELETE CASCADE,
    CONSTRAINT chk_feat_tr_locale CHECK (locale IN ('es', 'en'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE INDEX idx_feat_tr_locale_name ON feat_translations(locale, name);

INSERT INTO feat_translations (feat_id, locale, name, description, benefit, normal, special, source)
SELECT id, 'es', name, descripcion, Benefit, normal, Special, source
FROM feats;

INSERT INTO feat_translations (feat_id, locale, name)
SELECT id, 'en', original_name
FROM feats
WHERE original_name IS NOT NULL AND TRIM(original_name) <> '' AND original_name <> name;

ALTER TABLE feats ADD COLUMN external_id VARCHAR(64) NULL;
CREATE UNIQUE INDEX uq_feats_external_id ON feats(external_id);

-- ---------- Reglas ----------
CREATE TABLE rule_translations (
    rule_id     BIGINT       NOT NULL,
    locale      CHAR(2)      NOT NULL,
    name        VARCHAR(200) NOT NULL,
    description LONGTEXT,
    books       VARCHAR(200),
    pages       VARCHAR(100),
    PRIMARY KEY (rule_id, locale),
    CONSTRAINT fk_rule_tr_rule FOREIGN KEY (rule_id) REFERENCES rules(id) ON DELETE CASCADE,
    CONSTRAINT chk_rule_tr_locale CHECK (locale IN ('es', 'en'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE INDEX idx_rule_tr_locale_name ON rule_translations(locale, name);

INSERT INTO rule_translations (rule_id, locale, name, description, books, pages)
SELECT id, 'es', name, description, books, pages
FROM rules;

INSERT INTO rule_translations (rule_id, locale, name)
SELECT id, 'en', original_name
FROM rules
WHERE original_name IS NOT NULL AND TRIM(original_name) <> '' AND original_name <> name;

ALTER TABLE rules ADD COLUMN external_id VARCHAR(64) NULL;
CREATE UNIQUE INDEX uq_rules_external_id ON rules(external_id);
