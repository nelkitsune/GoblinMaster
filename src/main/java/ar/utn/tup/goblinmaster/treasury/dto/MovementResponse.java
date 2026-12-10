package ar.utn.tup.goblinmaster.treasury.dto;

import ar.utn.tup.goblinmaster.treasury.MovementType;
import ar.utn.tup.goblinmaster.treasury.money.Denomination;

import java.time.Instant;
import java.util.List;

/**
 * Un movimiento del historial. {@code actorUsername} es null si el autor se dio de baja.
 * {@code entries} trae solo los asientos de los monederos cuyo saldo puede ver quien pide.
 */
public record MovementResponse(
        Long id,
        MovementType type,
        Instant createdAt,
        String description,
        long amountCp,
        CoinsResponse requested,
        Denomination exchangeFrom,
        Denomination exchangeTo,
        String actorUsername,
        boolean actorIsMe,
        WalletRefResponse source,
        WalletRefResponse target,
        Long correctsMovementId,
        Long correctedByMovementId,
        List<EntryResponse> entries,
        boolean canCorrect,
        /** Solo para el director: está oculto para los jugadores y todavía no se reveló. */
        boolean concealed,
        /** Cuándo se reveló un movimiento que estaba oculto. */
        Instant revealedAt,
        /** Solo en un robo y solo para el director. */
        TheftResponse theft
) {}
