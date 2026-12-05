-- Fase 5 de la auditoría: la base repite los rangos que ya validan los DTO, para que un
-- error en el código o una carga manual no deje datos imposibles.
-- Solo agrega restricciones: no modifica filas. Los datos existentes ya las cumplen.

-- Iniciativa base de un personaje: CharacterCreateRequest admite de -100 a 100.
ALTER TABLE characters
    ADD CONSTRAINT chk_characters_initiative CHECK (base_initiative BETWEEN -100 AND 100);

-- XP de una sesión: CreateSessionXpLogRequest admite hasta 10.000.000 (el mínimo 0 ya existe).
ALTER TABLE session_xp_log
    ADD CONSTRAINT chk_xplog_xp_max CHECK (xp_gained <= 10000000);

-- Versión de sesión (revocación de tokens): solo crece desde 0.
ALTER TABLE users
    ADD CONSTRAINT chk_users_token_version CHECK (token_version >= 0);
