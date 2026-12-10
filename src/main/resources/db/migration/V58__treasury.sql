-- V58__treasury.sql
-- Tesorería de campaña: monederos de personajes y de entidades, con un historial inmutable.
--
-- Las monedas se guardan como monedas físicas por denominación (pt, po, pp, pc). No se normalizan
-- hacia arriba: 15 PO siguen siendo 15 PO. Valores en cobre: 1 PT = 1000, 1 PO = 100, 1 PP = 10.
-- Todo es BIGINT: nunca hay decimales ni punto flotante en la base.
--
-- Topes (los valida también el backend, en treasury/money/MoneyLimits):
--   cada denominación de un monedero, hasta 10^15 monedas;
--   cada operación, hasta 10^15 PC de valor.
--
-- Inmutabilidad del historial: wallet_movements y wallet_movement_entries no se editan ni se
-- borran. La garantía está en el código (entidades @Immutable, repositorios sin métodos de
-- escritura salvo el alta). No hay triggers: el usuario de la aplicación no tiene SUPER y, con el
-- binlog activo, MySQL rechaza CREATE TRIGGER (error 1419). Ver docs/tesoreria/.
--
-- Todas las FK son NO ACTION: las campañas se archivan y los usuarios se anonimizan, nunca se
-- borran. Además, MySQL no deja usar en un CHECK una columna con FK de acción referencial.

CREATE TABLE wallets (
    id                    BIGINT AUTO_INCREMENT PRIMARY KEY,
    campaign_id           BIGINT       NOT NULL,
    -- CHARACTER: el monedero de un personaje en una campaña (cuelga de campaign_characters).
    -- ENTITY: un monedero con nombre propio (fondo común, cofre, gremio...).
    kind                  VARCHAR(9)   NOT NULL,
    campaign_character_id BIGINT       NULL,
    name                  VARCHAR(100) NULL,
    description           VARCHAR(500) NULL,
    pt                    BIGINT       NOT NULL DEFAULT 0,
    po                    BIGINT       NOT NULL DEFAULT 0,
    pp                    BIGINT       NOT NULL DEFAULT 0,
    pc                    BIGINT       NOT NULL DEFAULT 0,
    -- PRIVATE: lo ven el director y el dueño. PARTY: lo ve toda la mesa.
    visibility            VARCHAR(7)   NOT NULL DEFAULT 'PRIVATE',
    -- Solo para entidades: qué pueden hacer los jugadores con ese fondo.
    players_can_deposit   BOOLEAN      NOT NULL DEFAULT FALSE,
    players_can_withdraw  BOOLEAN      NOT NULL DEFAULT FALSE,
    -- Solo para entidades: archivada = inactiva, de solo lectura.
    active                BOOLEAN      NOT NULL DEFAULT TRUE,
    -- Sube con cada movimiento. Sirve para que el cliente sepa si su copia está vieja.
    version               BIGINT       NOT NULL DEFAULT 0,
    created_at            DATETIME(6)  NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at            DATETIME(6)  NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    CONSTRAINT fk_w_campaign FOREIGN KEY (campaign_id) REFERENCES campaigns (id) ON DELETE NO ACTION,
    CONSTRAINT fk_w_campaign_character FOREIGN KEY (campaign_character_id) REFERENCES campaign_characters (id) ON DELETE NO ACTION,
    CONSTRAINT uq_w_campaign_character UNIQUE (campaign_character_id),
    CONSTRAINT chk_w_kind CHECK (kind IN ('CHARACTER', 'ENTITY')),
    CONSTRAINT chk_w_visibility CHECK (visibility IN ('PRIVATE', 'PARTY')),
    CONSTRAINT chk_w_shape CHECK (
        (kind = 'CHARACTER' AND campaign_character_id IS NOT NULL AND name IS NULL AND description IS NULL
            AND players_can_deposit = FALSE AND players_can_withdraw = FALSE AND active = TRUE)
        OR (kind = 'ENTITY' AND campaign_character_id IS NULL AND name IS NOT NULL)
    ),
    CONSTRAINT chk_w_coins CHECK (
        pt BETWEEN 0 AND 1000000000000000 AND po BETWEEN 0 AND 1000000000000000
        AND pp BETWEEN 0 AND 1000000000000000 AND pc BETWEEN 0 AND 1000000000000000
    ),
    CONSTRAINT chk_w_version CHECK (version >= 0)
);
CREATE INDEX idx_w_campaign ON wallets (campaign_id, kind, id);

-- Una operación de la tesorería. Nunca se edita ni se borra: un error se corrige con otro
-- movimiento (CORRECTION) que apunta al original.
CREATE TABLE wallet_movements (
    id                   BIGINT AUTO_INCREMENT PRIMARY KEY,
    campaign_id          BIGINT       NOT NULL,
    -- DEPOSIT: entra dinero a un monedero. WITHDRAWAL: sale de un monedero.
    -- TRANSFER: de un monedero a otro. EXCHANGE: cambio de monedas dentro de un monedero.
    -- ADJUSTMENT: ingreso o egreso administrativo del director.
    -- CORRECTION: deshace por valor otro movimiento.
    type                 VARCHAR(10)  NOT NULL,
    source_wallet_id     BIGINT       NULL,
    target_wallet_id     BIGINT       NULL,
    -- Valor de la operación en cobre. En un cambio, el valor de las monedas entregadas.
    amount_cp            BIGINT       NOT NULL,
    -- Las monedas pedidas, tal como quedaron después de expandir los decimales.
    -- En un cambio, las monedas entregadas.
    req_pt               BIGINT       NOT NULL DEFAULT 0,
    req_po               BIGINT       NOT NULL DEFAULT 0,
    req_pp               BIGINT       NOT NULL DEFAULT 0,
    req_pc               BIGINT       NOT NULL DEFAULT 0,
    -- Solo en un cambio: la denominación que se recibe.
    exchange_to          VARCHAR(2)   NULL,
    actor_user_id        BIGINT       NOT NULL,
    description          VARCHAR(255) NULL,
    corrects_movement_id BIGINT       NULL,
    -- Evita duplicados por reintentos: la misma clave del mismo usuario devuelve el original.
    idempotency_key      VARCHAR(64)  NOT NULL,
    -- SHA-256 del pedido: una clave repetida con otro contenido es un error (409).
    request_hash         CHAR(64)     NOT NULL,
    created_at           DATETIME(6)  NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    CONSTRAINT fk_wm_campaign FOREIGN KEY (campaign_id) REFERENCES campaigns (id) ON DELETE NO ACTION,
    CONSTRAINT fk_wm_source FOREIGN KEY (source_wallet_id) REFERENCES wallets (id) ON DELETE NO ACTION,
    CONSTRAINT fk_wm_target FOREIGN KEY (target_wallet_id) REFERENCES wallets (id) ON DELETE NO ACTION,
    CONSTRAINT fk_wm_actor FOREIGN KEY (actor_user_id) REFERENCES users (id) ON DELETE NO ACTION,
    CONSTRAINT fk_wm_corrects FOREIGN KEY (corrects_movement_id) REFERENCES wallet_movements (id) ON DELETE NO ACTION,
    CONSTRAINT uq_wm_corrects UNIQUE (corrects_movement_id),
    CONSTRAINT uq_wm_idempotency UNIQUE (actor_user_id, idempotency_key),
    CONSTRAINT chk_wm_type CHECK (type IN ('DEPOSIT', 'WITHDRAWAL', 'TRANSFER', 'EXCHANGE', 'ADJUSTMENT', 'CORRECTION')),
    CONSTRAINT chk_wm_req CHECK (req_pt >= 0 AND req_po >= 0 AND req_pp >= 0 AND req_pc >= 0),
    CONSTRAINT chk_wm_amount CHECK (
        amount_cp BETWEEN 1 AND 1000000000000000
        AND amount_cp = req_pt * 1000 + req_po * 100 + req_pp * 10 + req_pc
    ),
    CONSTRAINT chk_wm_exchange_to CHECK (exchange_to IS NULL OR exchange_to IN ('PT', 'PO', 'PP', 'PC')),
    -- Qué monederos lleva cada tipo.
    CONSTRAINT chk_wm_shape CHECK (
        (type = 'DEPOSIT' AND source_wallet_id IS NULL AND target_wallet_id IS NOT NULL)
        OR (type = 'WITHDRAWAL' AND source_wallet_id IS NOT NULL AND target_wallet_id IS NULL)
        OR (type = 'TRANSFER' AND source_wallet_id IS NOT NULL AND target_wallet_id IS NOT NULL
            AND source_wallet_id <> target_wallet_id)
        OR (type = 'EXCHANGE' AND source_wallet_id IS NOT NULL AND target_wallet_id IS NULL)
        OR (type IN ('ADJUSTMENT', 'CORRECTION')
            AND (source_wallet_id IS NOT NULL OR target_wallet_id IS NOT NULL)
            AND (source_wallet_id IS NULL OR target_wallet_id IS NULL OR source_wallet_id <> target_wallet_id))
    ),
    CONSTRAINT chk_wm_exchange_shape CHECK ((type = 'EXCHANGE') = (exchange_to IS NOT NULL)),
    CONSTRAINT chk_wm_correction_shape CHECK ((type = 'CORRECTION') = (corrects_movement_id IS NOT NULL))
);
CREATE INDEX idx_wm_campaign ON wallet_movements (campaign_id, id);
CREATE INDEX idx_wm_campaign_type ON wallet_movements (campaign_id, type, id);

-- Un asiento por monedero afectado: cuánto cambió cada denominación y cómo quedó el saldo.
-- Una transferencia es un movimiento con dos asientos (origen y destino).
CREATE TABLE wallet_movement_entries (
    id          BIGINT AUTO_INCREMENT PRIMARY KEY,
    movement_id BIGINT NOT NULL,
    wallet_id   BIGINT NOT NULL,
    d_pt        BIGINT NOT NULL,
    d_po        BIGINT NOT NULL,
    d_pp        BIGINT NOT NULL,
    d_pc        BIGINT NOT NULL,
    delta_cp    BIGINT NOT NULL,
    bal_pt      BIGINT NOT NULL,
    bal_po      BIGINT NOT NULL,
    bal_pp      BIGINT NOT NULL,
    bal_pc      BIGINT NOT NULL,
    CONSTRAINT fk_wme_movement FOREIGN KEY (movement_id) REFERENCES wallet_movements (id) ON DELETE NO ACTION,
    CONSTRAINT fk_wme_wallet FOREIGN KEY (wallet_id) REFERENCES wallets (id) ON DELETE NO ACTION,
    CONSTRAINT uq_wme_movement_wallet UNIQUE (movement_id, wallet_id),
    CONSTRAINT chk_wme_delta CHECK (delta_cp = d_pt * 1000 + d_po * 100 + d_pp * 10 + d_pc),
    CONSTRAINT chk_wme_balance CHECK (bal_pt >= 0 AND bal_po >= 0 AND bal_pp >= 0 AND bal_pc >= 0)
);
CREATE INDEX idx_wme_wallet ON wallet_movement_entries (wallet_id, movement_id);

-- Configuración de la tesorería por campaña. Si no hay fila, valen los valores por defecto.
CREATE TABLE treasury_settings (
    campaign_id          BIGINT      NOT NULL PRIMARY KEY,
    -- Si los jugadores pueden transferir de su personaje a otro personaje.
    players_can_transfer BOOLEAN     NOT NULL DEFAULT FALSE,
    updated_at           DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    CONSTRAINT fk_ts_campaign FOREIGN KEY (campaign_id) REFERENCES campaigns (id) ON DELETE NO ACTION
);
