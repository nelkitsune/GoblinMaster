package ar.utn.tup.goblinmaster.treasury.dto;

import ar.utn.tup.goblinmaster.treasury.money.CoinDelta;
import ar.utn.tup.goblinmaster.treasury.money.Coins;

/** Monedas por denominación (en una variación, con signo) y su valor total en cobre. */
public record CoinsResponse(long pt, long po, long pp, long pc, long totalCp) {

    public static CoinsResponse of(Coins c) {
        return c == null ? null : new CoinsResponse(c.pt(), c.po(), c.pp(), c.pc(), c.toCopper());
    }

    public static CoinsResponse of(CoinDelta d) {
        return new CoinsResponse(d.pt(), d.po(), d.pp(), d.pc(), d.toCopper());
    }
}
