package ar.utn.tup.goblinmaster.treasury.dto;

import ar.utn.tup.goblinmaster.treasury.money.Denomination;

import java.util.EnumMap;
import java.util.Map;

/**
 * Cantidad escrita por el usuario: un número por denominación, como texto, con coma o punto para
 * los decimales ("175,5"). Se lee con CoinAmountParser, nunca como double.
 */
public record CoinsInput(String pt, String po, String pp, String pc) {

    public Map<Denomination, String> toMap() {
        Map<Denomination, String> m = new EnumMap<>(Denomination.class);
        m.put(Denomination.PT, pt);
        m.put(Denomination.PO, po);
        m.put(Denomination.PP, pp);
        m.put(Denomination.PC, pc);
        return m;
    }
}
