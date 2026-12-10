-- V59__treasury_theft.sql
-- Robos del director (tesorería): un movimiento THEFT saca dinero de un monedero y lo lleva a
-- otro (el ladrón) o a ningún lado. Si el jugador no se da cuenta, el movimiento queda oculto
-- para los jugadores: el saldo baja, pero el movimiento solo lo ve el director, que puede
-- revelarlo después. Sigue registrado: la tesorería conserva la auditoría completa.
--
-- Revelar no edita el movimiento (el historial sigue siendo inmutable): agrega una fila en
-- wallet_movement_reveals.
--
-- MySQL no deja borrar y recrear un CHECK con el mismo nombre en un solo ALTER: van separados.

ALTER TABLE wallet_movements
    -- Oculto para los jugadores (un robo que no notaron, o la corrección de un robo oculto).
    ADD COLUMN concealed        BOOLEAN  NOT NULL DEFAULT FALSE AFTER description,
    -- La tirada, si la hubo: la CD del ladrón y el resultado de Percepción del jugador.
    ADD COLUMN theft_dc         SMALLINT NULL AFTER concealed,
    ADD COLUMN theft_perception SMALLINT NULL AFTER theft_dc,
    -- Si el jugador se dio cuenta (sin tirada: no).
    ADD COLUMN theft_noticed    BOOLEAN  NULL AFTER theft_perception;

ALTER TABLE wallet_movements DROP CHECK chk_wm_type;
ALTER TABLE wallet_movements ADD CONSTRAINT chk_wm_type
    CHECK (type IN ('DEPOSIT', 'WITHDRAWAL', 'TRANSFER', 'EXCHANGE', 'ADJUSTMENT', 'CORRECTION', 'THEFT'));

ALTER TABLE wallet_movements DROP CHECK chk_wm_shape;
ALTER TABLE wallet_movements ADD CONSTRAINT chk_wm_shape CHECK (
    (type = 'DEPOSIT' AND source_wallet_id IS NULL AND target_wallet_id IS NOT NULL)
    OR (type = 'WITHDRAWAL' AND source_wallet_id IS NOT NULL AND target_wallet_id IS NULL)
    OR (type = 'TRANSFER' AND source_wallet_id IS NOT NULL AND target_wallet_id IS NOT NULL
        AND source_wallet_id <> target_wallet_id)
    OR (type = 'EXCHANGE' AND source_wallet_id IS NOT NULL AND target_wallet_id IS NULL)
    OR (type IN ('ADJUSTMENT', 'CORRECTION')
        AND (source_wallet_id IS NOT NULL OR target_wallet_id IS NOT NULL)
        AND (source_wallet_id IS NULL OR target_wallet_id IS NULL OR source_wallet_id <> target_wallet_id))
    -- Un robo siempre sale de un monedero; el destino es opcional (el dinero puede desaparecer).
    OR (type = 'THEFT' AND source_wallet_id IS NOT NULL
        AND (target_wallet_id IS NULL OR source_wallet_id <> target_wallet_id))
);

ALTER TABLE wallet_movements
    ADD CONSTRAINT chk_wm_theft_shape CHECK ((type = 'THEFT') = (theft_noticed IS NOT NULL)),
    -- Los IS NOT NULL son necesarios: un CHECK que da NULL pasa, y "NULL BETWEEN 0 AND 999" es NULL.
    ADD CONSTRAINT chk_wm_theft_roll CHECK (
        (theft_dc IS NULL AND theft_perception IS NULL)
        OR (type = 'THEFT' AND theft_dc IS NOT NULL AND theft_perception IS NOT NULL
            AND theft_dc BETWEEN 0 AND 999 AND theft_perception BETWEEN 0 AND 999)
    ),
    ADD CONSTRAINT chk_wm_concealed CHECK (
        concealed = FALSE
        OR type = 'CORRECTION'
        OR (type = 'THEFT' AND theft_noticed IS NOT NULL AND theft_noticed = FALSE)
    );

-- Movimientos ocultos que el director reveló. Una fila por movimiento; nunca se borra.
CREATE TABLE wallet_movement_reveals (
    movement_id         BIGINT      NOT NULL PRIMARY KEY,
    revealed_by_user_id BIGINT      NOT NULL,
    revealed_at         DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    CONSTRAINT fk_wmr_movement FOREIGN KEY (movement_id) REFERENCES wallet_movements (id) ON DELETE NO ACTION,
    CONSTRAINT fk_wmr_user FOREIGN KEY (revealed_by_user_id) REFERENCES users (id) ON DELETE NO ACTION
);
