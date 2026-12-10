package ar.utn.tup.goblinmaster.treasury.money;

/**
 * Las cuatro denominaciones, de mayor a menor. {@code copper} es cuánto vale una moneda en cobre
 * (la unidad mínima) y {@code maxDecimals} cuántos decimales admite una cantidad escrita en esa
 * denominación sin perder exactitud: 1,5 PO = 1 PO y 5 PP, pero 1,55 PP no existe.
 */
public enum Denomination {
    PT(1000, 3),
    PO(100, 2),
    PP(10, 1),
    PC(1, 0);

    private final long copper;
    private final int maxDecimals;

    Denomination(long copper, int maxDecimals) {
        this.copper = copper;
        this.maxDecimals = maxDecimals;
    }

    public long copper() {
        return copper;
    }

    public int maxDecimals() {
        return maxDecimals;
    }

    /** La denominación inmediatamente menor, o {@code null} si es el cobre. */
    public Denomination lower() {
        int next = ordinal() + 1;
        return next < values().length ? values()[next] : null;
    }
}
