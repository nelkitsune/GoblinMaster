package ar.utn.tup.goblinmaster.treasury.dto;

import ar.utn.tup.goblinmaster.treasury.MovementType;
import ar.utn.tup.goblinmaster.treasury.money.Denomination;

import java.util.List;

/**
 * Resultado de una operación sin guardarla. {@code requested}: las monedas que se mueven (con
 * los decimales ya convertidos). En un cambio, {@code received} son las que se reciben.
 * {@code wallets} trae solo los monederos cuyo saldo puede ver quien pide.
 */
public record PreviewResponse(
        MovementType type,
        CoinsResponse requested,
        CoinsResponse received,
        Denomination exchangeTo,
        List<PreviewWallet> wallets,
        /** Solo en un robo: si el jugador se daría cuenta con esa tirada. */
        Boolean noticed
) {
    public record PreviewWallet(Long walletId, String label, CoinsResponse before, CoinsResponse after, CoinsResponse delta) {}
}
