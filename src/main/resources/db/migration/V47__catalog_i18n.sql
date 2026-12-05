-- V47__catalog_i18n.sql
-- Catálogos bilingües: escuelas, subescuelas y clases lanzadoras.
-- Son tablas chicas y casi fijas, así que llevan una columna por idioma (name_es, name_en)
-- en lugar de una tabla de traducciones.

-- ---------- Escuelas ----------
ALTER TABLE spell_schools RENAME COLUMN name TO name_es;
ALTER TABLE spell_schools ADD COLUMN name_en VARCHAR(128) NULL AFTER name_es;

UPDATE spell_schools SET name_en = 'Abjuration'    WHERE code = 'ABJURATION';
UPDATE spell_schools SET name_en = 'Conjuration'   WHERE code = 'CONJURATION';
UPDATE spell_schools SET name_en = 'Divination'    WHERE code = 'DIVINATION';
UPDATE spell_schools SET name_en = 'Enchantment'   WHERE code = 'ENCHANTMENT';
UPDATE spell_schools SET name_en = 'Evocation'     WHERE code = 'EVOCATION';
UPDATE spell_schools SET name_en = 'Illusion'      WHERE code = 'ILLUSION';
UPDATE spell_schools SET name_en = 'Necromancy'    WHERE code = 'NECROMANCY';
UPDATE spell_schools SET name_en = 'Transmutation' WHERE code = 'TRANSMUTATION';

INSERT INTO spell_schools (code, name_es, name_en)
SELECT 'UNIVERSAL', 'Universal', 'Universal'
WHERE NOT EXISTS (SELECT 1 FROM spell_schools WHERE code = 'UNIVERSAL');

-- Las escuelas que haya creado alguien a mano quedan con el mismo nombre en inglés.
UPDATE spell_schools SET name_en = name_es WHERE name_en IS NULL;
ALTER TABLE spell_schools MODIFY name_en VARCHAR(128) NOT NULL;

-- ---------- Subescuelas ----------
-- Hasta ahora la única clave era el nombre en español; se agrega un código estable.
ALTER TABLE spell_subschools RENAME COLUMN name TO name_es;
ALTER TABLE spell_subschools ADD COLUMN code VARCHAR(64) NULL AFTER school_id;
ALTER TABLE spell_subschools ADD COLUMN name_en VARCHAR(100) NULL AFTER name_es;

UPDATE spell_subschools SET code = 'SCRYING',       name_en = 'Scrying'       WHERE name_es = 'Escudriñamiento';
UPDATE spell_subschools SET code = 'CALLING',       name_en = 'Calling'       WHERE name_es = 'Llamada';
UPDATE spell_subschools SET code = 'CREATION',      name_en = 'Creation'      WHERE name_es = 'Creación';
UPDATE spell_subschools SET code = 'HEALING',       name_en = 'Healing'       WHERE name_es = 'Curación';
UPDATE spell_subschools SET code = 'SUMMONING',     name_en = 'Summoning'     WHERE name_es = 'Convocación';
UPDATE spell_subschools SET code = 'TELEPORTATION', name_en = 'Teleportation' WHERE name_es = 'Teletransporte';
UPDATE spell_subschools SET code = 'CHARM',         name_en = 'Charm'         WHERE name_es = 'Hechizo';
UPDATE spell_subschools SET code = 'COMPULSION',    name_en = 'Compulsion'    WHERE name_es = 'Compulsión';
UPDATE spell_subschools SET code = 'FIGMENT',       name_en = 'Figment'       WHERE name_es = 'Quimera';
UPDATE spell_subschools SET code = 'GLAMER',        name_en = 'Glamer'        WHERE name_es = 'Engaño';
UPDATE spell_subschools SET code = 'PATTERN',       name_en = 'Pattern'       WHERE name_es = 'Pauta';
UPDATE spell_subschools SET code = 'PHANTASM',      name_en = 'Phantasm'      WHERE name_es = 'Fantasmagoría';
UPDATE spell_subschools SET code = 'SHADOW',        name_en = 'Shadow'        WHERE name_es = 'Sombra';
UPDATE spell_subschools SET code = 'POLYMORPH',     name_en = 'Polymorph'     WHERE name_es = 'Polimorfia';

-- Subescuelas creadas a mano: código derivado del id para que sea único.
UPDATE spell_subschools SET code = CONCAT('CUSTOM_', id) WHERE code IS NULL;
UPDATE spell_subschools SET name_en = name_es WHERE name_en IS NULL;
ALTER TABLE spell_subschools MODIFY code VARCHAR(64) NOT NULL;
ALTER TABLE spell_subschools MODIFY name_en VARCHAR(100) NOT NULL;
CREATE UNIQUE INDEX uq_subschools_code ON spell_subschools(code);

-- ---------- Clases lanzadoras ----------
ALTER TABLE spell_classes RENAME COLUMN name TO name_es;
ALTER TABLE spell_classes ADD COLUMN name_en VARCHAR(128) NULL AFTER name_es;

UPDATE spell_classes SET name_en = 'Wizard'      WHERE code = 'WIZARD';
UPDATE spell_classes SET name_en = 'Sorcerer'    WHERE code = 'SORCERER';
UPDATE spell_classes SET name_en = 'Magus'       WHERE code = 'MAGUS';
UPDATE spell_classes SET name_en = 'Occultist'   WHERE code = 'OCCULTIST';
UPDATE spell_classes SET name_en = 'Bloodrager'  WHERE code = 'BLOODRAGER';
UPDATE spell_classes SET name_en = 'Bard'        WHERE code = 'BARD';
UPDATE spell_classes SET name_en = 'Cleric'      WHERE code = 'CLERIC';
UPDATE spell_classes SET name_en = 'Druid'       WHERE code = 'DRUID';
UPDATE spell_classes SET name_en = 'Inquisitor'  WHERE code = 'INQUISITOR';
UPDATE spell_classes SET name_en = 'Shaman'      WHERE code = 'SHAMAN';
UPDATE spell_classes SET name_en = 'Alchemist'   WHERE code = 'ALCHEMIST';
UPDATE spell_classes SET name_en = 'Summoner'    WHERE code = 'SUMMONER';
UPDATE spell_classes SET name_en = 'Witch'       WHERE code = 'WITCH';
UPDATE spell_classes SET name_en = 'Psionicist'  WHERE code = 'PSIONICIST';
UPDATE spell_classes SET name_en = 'Antipaladin' WHERE code = 'ANTIPALADIN';
UPDATE spell_classes SET name_en = 'Paladin'     WHERE code = 'PALADIN';
UPDATE spell_classes SET name_en = 'Ranger'      WHERE code = 'RANGER';

-- Clases lanzadoras que aparecen en el contenido oficial y no estaban cargadas.
INSERT INTO spell_classes (code, name_es, name_en)
SELECT v.code, v.name_es, v.name_en
FROM (
    SELECT 'ARCANIST' AS code, 'Arcanista' AS name_es, 'Arcanist' AS name_en
    UNION ALL SELECT 'ORACLE',             'Oráculo',                  'Oracle'
    UNION ALL SELECT 'PSYCHIC',            'Psíquico',                 'Psychic'
    UNION ALL SELECT 'WARPRIEST',          'Sacerdote guerrero',       'Warpriest'
    UNION ALL SELECT 'SKALD',              'Escaldo',                  'Skald'
    UNION ALL SELECT 'HUNTER',             'Cazador',                  'Hunter'
    UNION ALL SELECT 'MESMERIST',          'Mesmerista',               'Mesmerist'
    UNION ALL SELECT 'SPIRITUALIST',       'Espiritualista',           'Spiritualist'
    UNION ALL SELECT 'INVESTIGATOR',       'Investigador',             'Investigator'
    UNION ALL SELECT 'SUMMONER_UNCHAINED', 'Convocador desencadenado', 'Unchained Summoner'
    UNION ALL SELECT 'MEDIUM',             'Médium',                   'Medium'
    UNION ALL SELECT 'ADEPT',              'Adepto',                   'Adept'
) v
WHERE NOT EXISTS (SELECT 1 FROM spell_classes c WHERE c.code = v.code);

UPDATE spell_classes SET name_en = name_es WHERE name_en IS NULL;
ALTER TABLE spell_classes MODIFY name_en VARCHAR(128) NOT NULL;
