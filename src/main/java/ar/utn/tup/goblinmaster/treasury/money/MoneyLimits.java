package ar.utn.tup.goblinmaster.treasury.money;

/**
 * Topes de la tesorería. Son los mismos que los CHECK de V58. Con estos valores ninguna cuenta
 * desborda un {@code long}: 10^15 PT valen 10^18 PC, por debajo de 9,2 x 10^18.
 */
public final class MoneyLimits {

    /** Máximo de monedas de una denominación en un monedero. */
    public static final long MAX_COINS = 1_000_000_000_000_000L;

    /** Máximo valor, en cobre, de una sola operación. */
    public static final long MAX_OPERATION_CP = 1_000_000_000_000_000L;

    private MoneyLimits() {
    }
}
