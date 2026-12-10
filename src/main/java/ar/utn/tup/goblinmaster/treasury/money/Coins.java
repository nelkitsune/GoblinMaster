package ar.utn.tup.goblinmaster.treasury.money;

/**
 * Una cantidad de monedas físicas por denominación: un saldo o un monto. Nunca es negativa y no
 * se normaliza: 15 PO son 15 PO, no 1 PT y 5 PO. Es inmutable y toda la aritmética es entera y
 * con control de desbordamiento ({@link Math#addExact}).
 */
public record Coins(long pt, long po, long pp, long pc) {

    public static final Coins ZERO = new Coins(0, 0, 0, 0);

    public Coins {
        if (pt < 0 || po < 0 || pp < 0 || pc < 0) {
            throw new IllegalArgumentException("Coins no admite cantidades negativas");
        }
    }

    public static Coins of(Denomination d, long amount) {
        return ZERO.with(d, amount);
    }

    public long get(Denomination d) {
        return switch (d) {
            case PT -> pt;
            case PO -> po;
            case PP -> pp;
            case PC -> pc;
        };
    }

    public Coins with(Denomination d, long amount) {
        return switch (d) {
            case PT -> new Coins(amount, po, pp, pc);
            case PO -> new Coins(pt, amount, pp, pc);
            case PP -> new Coins(pt, po, amount, pc);
            case PC -> new Coins(pt, po, pp, amount);
        };
    }

    public Coins plus(Coins other) {
        return new Coins(Math.addExact(pt, other.pt), Math.addExact(po, other.po),
                Math.addExact(pp, other.pp), Math.addExact(pc, other.pc));
    }

    /** Valor total en cobre. */
    public long toCopper() {
        long total = 0;
        for (Denomination d : Denomination.values()) {
            total = Math.addExact(total, Math.multiplyExact(get(d), d.copper()));
        }
        return total;
    }

    public boolean isZero() {
        return pt == 0 && po == 0 && pp == 0 && pc == 0;
    }

    /** Aplica una variación. Falla si alguna denominación quedaría negativa. */
    public Coins apply(CoinDelta delta) {
        return new Coins(Math.addExact(pt, delta.pt()), Math.addExact(po, delta.po()),
                Math.addExact(pp, delta.pp()), Math.addExact(pc, delta.pc()));
    }

    /** Lanza {@link MoneyException#WALLET_LIMIT} si alguna denominación pasa el tope de un monedero. */
    public Coins requireWithinWalletLimit() {
        for (Denomination d : Denomination.values()) {
            if (get(d) > MoneyLimits.MAX_COINS) {
                throw new MoneyException(MoneyException.WALLET_LIMIT);
            }
        }
        return this;
    }

    /**
     * Reparte un valor en cobre en monedas, empezando por {@code top} y bajando. Se usa para el
     * vuelto y para los decimales: nunca sube a una denominación mayor que {@code top}.
     */
    public static Coins expandDown(long copper, Denomination top) {
        if (copper < 0) {
            throw new IllegalArgumentException("valor negativo");
        }
        Coins out = ZERO;
        long rest = copper;
        for (Denomination d = top; d != null; d = d.lower()) {
            long n = rest / d.copper();
            out = out.with(d, n);
            rest -= n * d.copper();
        }
        return out;
    }
}
