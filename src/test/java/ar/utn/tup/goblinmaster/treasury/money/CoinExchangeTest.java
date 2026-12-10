package ar.utn.tup.goblinmaster.treasury.money;

import ar.utn.tup.goblinmaster.treasury.money.CoinExchange.Exchange;
import org.junit.jupiter.api.Test;

import java.util.SplittableRandom;

import static ar.utn.tup.goblinmaster.treasury.money.Denomination.PC;
import static ar.utn.tup.goblinmaster.treasury.money.Denomination.PO;
import static ar.utn.tup.goblinmaster.treasury.money.Denomination.PP;
import static ar.utn.tup.goblinmaster.treasury.money.Denomination.PT;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** TM-20..25: cambio de monedas dentro de un monedero. */
class CoinExchangeTest {

    private static Coins c(long pt, long po, long pp, long pc) {
        return new Coins(pt, po, pp, pc);
    }

    private static String codeOf(Runnable r) {
        try {
            r.run();
        } catch (MoneyException e) {
            return e.code();
        }
        throw new AssertionError("se esperaba una MoneyException");
    }

    @Test
    void TM20_todoElOroACobreEsExacto() {
        Exchange e = CoinExchange.exchange(c(1, 7, 2, 3), PO, PC, null);
        assertThat(e.balance()).isEqualTo(c(1, 0, 2, 703));
        assertThat(e.given()).isEqualTo(Coins.of(PO, 7));
        assertThat(e.received()).isEqualTo(Coins.of(PC, 700));
        assertThat(e.delta().toCopper()).isZero();
    }

    @Test
    void TM21_todoElCobreAPlatinoDejaElRestoEnCobre() {
        Exchange e = CoinExchange.exchange(c(0, 0, 0, 2345), PC, PT, null);
        assertThat(e.balance()).isEqualTo(c(2, 0, 0, 345));
        assertThat(e.given()).isEqualTo(Coins.of(PC, 2000));
        assertThat(e.received()).isEqualTo(Coins.of(PT, 2));
    }

    @Test
    void TM22_unaCantidadParcialEnLosDosSentidos() {
        assertThat(CoinExchange.exchange(c(0, 5, 0, 0), PO, PP, 3L).balance()).isEqualTo(c(0, 2, 30, 0));
        assertThat(CoinExchange.exchange(c(0, 0, 25, 0), PP, PO, 25L).balance()).isEqualTo(c(0, 2, 5, 0));
        assertThat(CoinExchange.exchange(c(3, 0, 0, 0), PT, PO, 1L).balance()).isEqualTo(c(2, 10, 0, 0));
    }

    @Test
    void TM23_errores() {
        assertThat(codeOf(() -> CoinExchange.exchange(c(0, 5, 0, 0), PO, PO, 1L))).isEqualTo(MoneyException.SAME_DENOMINATION);
        assertThat(codeOf(() -> CoinExchange.exchange(c(0, 5, 0, 0), PO, PP, 6L))).isEqualTo(MoneyException.INSUFFICIENT_FUNDS);
        assertThat(codeOf(() -> CoinExchange.exchange(c(0, 5, 0, 0), PP, PO, null))).isEqualTo(MoneyException.ZERO_AMOUNT);
        assertThat(codeOf(() -> CoinExchange.exchange(c(0, 5, 0, 0), PO, PP, 0L))).isEqualTo(MoneyException.ZERO_AMOUNT);
        assertThat(codeOf(() -> CoinExchange.exchange(c(0, 0, 0, 999), PC, PT, null))).isEqualTo(MoneyException.EXCHANGE_TOO_SMALL);
        MoneyException e = (MoneyException) org.assertj.core.api.Assertions.catchThrowable(
                () -> CoinExchange.exchange(c(0, 0, 0, 999), PC, PT, null));
        assertThat(e.args()).containsExactly(1000L, "PC", "PT");
    }

    @Test
    void TM24_elTopeDelMonederoTambienValeAlCambiar() {
        // 10^15 PT a cobre serían 10^18 PC: pasa el tope de monedas por denominación.
        assertThatThrownBy(() -> CoinExchange.exchange(c(MoneyLimits.MAX_COINS, 0, 0, 0), PT, PC, null))
                .extracting(e -> ((MoneyException) e).code()).isEqualTo(MoneyException.WALLET_LIMIT);
    }

    @Test
    void TM25_propiedadElCambioConservaElValor() {
        SplittableRandom rnd = new SplittableRandom(42);
        Denomination[] ds = Denomination.values();
        for (int i = 0; i < 10_000; i++) {
            Coins balance = c(rnd.nextLong(5), rnd.nextLong(50), rnd.nextLong(500), rnd.nextLong(5000));
            Denomination from = ds[rnd.nextInt(4)];
            Denomination to = ds[rnd.nextInt(4)];
            if (from == to || balance.get(from) == 0) {
                continue;
            }
            Long amount = rnd.nextBoolean() ? null : 1 + rnd.nextLong(balance.get(from));
            try {
                Exchange e = CoinExchange.exchange(balance, from, to, amount);
                assertThat(e.balance().toCopper()).isEqualTo(balance.toCopper());
                assertThat(e.given().toCopper()).isEqualTo(e.received().toCopper());
                assertThat(balance.apply(e.delta())).isEqualTo(e.balance());
            } catch (MoneyException ex) {
                assertThat(ex.code()).isEqualTo(MoneyException.EXCHANGE_TOO_SMALL);
            }
        }
    }
}
