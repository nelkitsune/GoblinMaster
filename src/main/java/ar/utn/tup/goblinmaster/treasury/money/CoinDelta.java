package ar.utn.tup.goblinmaster.treasury.money;

/** Variación con signo de cada denominación de un monedero. Es lo que guarda cada asiento. */
public record CoinDelta(long pt, long po, long pp, long pc) {

    public static final CoinDelta ZERO = new CoinDelta(0, 0, 0, 0);

    /** De {@code before} a {@code after}. */
    public static CoinDelta between(Coins before, Coins after) {
        return new CoinDelta(Math.subtractExact(after.pt(), before.pt()), Math.subtractExact(after.po(), before.po()),
                Math.subtractExact(after.pp(), before.pp()), Math.subtractExact(after.pc(), before.pc()));
    }

    public static CoinDelta credit(Coins coins) {
        return new CoinDelta(coins.pt(), coins.po(), coins.pp(), coins.pc());
    }

    public long get(Denomination d) {
        return switch (d) {
            case PT -> pt;
            case PO -> po;
            case PP -> pp;
            case PC -> pc;
        };
    }

    /** Variación total en cobre. Es cero en un cambio de monedas. */
    public long toCopper() {
        long total = 0;
        for (Denomination d : Denomination.values()) {
            total = Math.addExact(total, Math.multiplyExact(get(d), d.copper()));
        }
        return total;
    }
}
