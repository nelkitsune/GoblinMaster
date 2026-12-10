package ar.utn.tup.goblinmaster.treasury.money;

/**
 * Cambio de monedas dentro de un monedero. El valor total nunca cambia.
 * <ul>
 *   <li>Hacia abajo es exacto: 3 PO dan 30 PP.</li>
 *   <li>Hacia arriba solo se cambian unidades enteras de la moneda destino y el resto queda en
 *       la de origen: 2.345 PC a PT dan 2 PT y quedan 345 PC.</li>
 * </ul>
 */
public final class CoinExchange {

    /**
     * @param balance  el saldo nuevo
     * @param delta    la variación de cada denominación (suma cero en cobre)
     * @param given    las monedas que se entregaron de la denominación de origen
     * @param received las monedas que se recibieron de la denominación destino
     */
    public record Exchange(Coins balance, CoinDelta delta, Coins given, Coins received) {
    }

    private CoinExchange() {
    }

    /**
     * @param amount cuántas monedas de {@code from} cambiar, o {@code null} para cambiar todas
     */
    public static Exchange exchange(Coins balance, Denomination from, Denomination to, Long amount) {
        if (from == to) {
            throw new MoneyException(MoneyException.SAME_DENOMINATION);
        }
        long have = balance.get(from);
        long offered = amount == null ? have : amount;
        if (offered <= 0) {
            throw new MoneyException(MoneyException.ZERO_AMOUNT);
        }
        if (offered > have) {
            throw new MoneyException(MoneyException.INSUFFICIENT_FUNDS);
        }

        long given;
        long received;
        if (from.copper() > to.copper()) {
            given = offered;
            received = Math.multiplyExact(offered, from.copper() / to.copper());
        } else {
            long ratio = to.copper() / from.copper();
            received = offered / ratio;
            if (received == 0) {
                throw new MoneyException(MoneyException.EXCHANGE_TOO_SMALL, ratio, from.name(), to.name());
            }
            given = received * ratio;
        }

        Coins after = balance.with(from, have - given)
                .with(to, Math.addExact(balance.get(to), received))
                .requireWithinWalletLimit();
        return new Exchange(after, CoinDelta.between(balance, after), Coins.of(from, given), Coins.of(to, received));
    }
}
