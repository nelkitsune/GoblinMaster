package ar.utn.tup.goblinmaster.treasury.money;

/**
 * Paga un monto con las monedas de un monedero, dando vuelto si hace falta, como en la mesa.
 *
 * <ol>
 *   <li>Si el valor del saldo no alcanza, falla con {@link MoneyException#INSUFFICIENT_FUNDS}.</li>
 *   <li>Usa las monedas pedidas que haya: pagar 15 PP con 20 PP en la bolsa entrega 15 PP.</li>
 *   <li>Lo que falta lo paga con el resto de las monedas, de la mayor a la menor, sin pasarse:
 *       pagar 1 PO sin oro pero con 10 PP entrega las 10 PP antes que romper un PT.</li>
 *   <li>Si aun así queda un resto, rompe la moneda más chica que lo cubre y el vuelto vuelve al
 *       monedero repartido hacia abajo: pagar 5 PC con 1 PO deja 9 PP y 5 PC.</li>
 * </ol>
 *
 * Siempre existe esa moneda: después del paso 3, toda denominación con monedas sobrantes vale
 * más que el resto. El resultado es determinista y conserva el valor:
 * {@code nuevoSaldo.toCopper() == saldo.toCopper() - pedido.toCopper()}.
 */
public final class PaymentCalculator {

    /** El saldo después de pagar y la variación de cada denominación (con el vuelto incluido). */
    public record Payment(Coins balance, CoinDelta delta) {
    }

    private PaymentCalculator() {
    }

    public static Payment pay(Coins balance, Coins request) {
        long due = request.toCopper();
        if (due <= 0) {
            throw new MoneyException(MoneyException.ZERO_AMOUNT);
        }
        if (balance.toCopper() < due) {
            throw new MoneyException(MoneyException.INSUFFICIENT_FUNDS);
        }

        Coins left = balance;
        long rest = due;

        // 2. Las mismas monedas que se pidieron.
        for (Denomination d : Denomination.values()) {
            long take = Math.min(left.get(d), request.get(d));
            left = left.with(d, left.get(d) - take);
            rest -= take * d.copper();
        }

        // 3. El resto, con las demás monedas, de mayor a menor y sin pasarse.
        for (Denomination d : Denomination.values()) {
            if (rest == 0) {
                break;
            }
            long take = Math.min(left.get(d), rest / d.copper());
            left = left.with(d, left.get(d) - take);
            rest -= take * d.copper();
        }

        // 4. Se rompe la moneda más chica que cubre lo que falta.
        if (rest > 0) {
            Denomination broken = null;
            for (Denomination d : Denomination.values()) {
                if (left.get(d) > 0 && d.copper() > rest) {
                    broken = d; // la última que cumple es la más chica
                }
            }
            if (broken == null || broken.lower() == null) {
                // No puede pasar si el saldo alcanza; se deja como red de seguridad.
                throw new MoneyException(MoneyException.INSUFFICIENT_FUNDS);
            }
            left = left.with(broken, left.get(broken) - 1)
                    .plus(Coins.expandDown(broken.copper() - rest, broken.lower()));
        }

        left.requireWithinWalletLimit();
        return new Payment(left, CoinDelta.between(balance, left));
    }
}
