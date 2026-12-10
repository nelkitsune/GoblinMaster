package ar.utn.tup.goblinmaster.treasury.stream;

import java.util.Set;

/**
 * Algo cambió en la tesorería de una campaña. Se publica dentro de la transacción y se reparte
 * por SSE recién después del commit ({@link TreasuryStreamService}), filtrado por lo que puede
 * ver cada suscriptor.
 *
 * @param walletIds  monederos cuyo saldo o datos cambiaron
 * @param movementId el movimiento nuevo o revelado, si lo hay
 * @param concealed  si ese movimiento está oculto para los jugadores (un robo que no notaron)
 */
public record TreasuryChanged(Long campaignId, Kind kind, Set<Long> walletIds, Long movementId, boolean concealed) {

    public enum Kind {
        /** Un movimiento nuevo (también una corrección). */
        MOVEMENT,
        /** El director reveló un robo oculto. */
        REVEAL,
        /** Un monedero cambió de datos o de visibilidad, o cambió qué monederos hay. */
        WALLET,
        /** La configuración de la tesorería. */
        SETTINGS;

        /** El nombre del evento SSE. */
        public String eventName() {
            return name().toLowerCase();
        }
    }

    public TreasuryChanged {
        walletIds = walletIds == null ? Set.of() : Set.copyOf(walletIds);
    }

    public static TreasuryChanged movement(Long campaignId, Set<Long> walletIds, Long movementId, boolean concealed) {
        return new TreasuryChanged(campaignId, Kind.MOVEMENT, walletIds, movementId, concealed);
    }

    public static TreasuryChanged reveal(Long campaignId, Set<Long> walletIds, Long movementId) {
        return new TreasuryChanged(campaignId, Kind.REVEAL, walletIds, movementId, false);
    }

    /** Sin ids: cambió algo que afecta a qué monederos ve cada uno (un PNJ que se muestra, un personaje que se quita). */
    public static TreasuryChanged wallets(Long campaignId, Set<Long> walletIds) {
        return new TreasuryChanged(campaignId, Kind.WALLET, walletIds, null, false);
    }

    public static TreasuryChanged settings(Long campaignId) {
        return new TreasuryChanged(campaignId, Kind.SETTINGS, Set.of(), null, false);
    }
}
