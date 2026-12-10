package ar.utn.tup.goblinmaster.treasury.money;

import ar.utn.tup.goblinmaster.treasury.money.PaymentCalculator.Payment;
import org.junit.jupiter.api.Test;

import java.util.SplittableRandom;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** TM-10..16: pagos con monedas físicas y vuelto. */
class PaymentCalculatorTest {

    private static Coins c(long pt, long po, long pp, long pc) {
        return new Coins(pt, po, pp, pc);
    }

    @Test
    void TM10_conLasMonedasPedidasSePagaExacto() {
        Payment p = PaymentCalculator.pay(c(0, 3, 20, 0), c(0, 0, 15, 0));
        assertThat(p.balance()).isEqualTo(c(0, 3, 5, 0));
        assertThat(p.delta()).isEqualTo(new CoinDelta(0, 0, -15, 0));
    }

    @Test
    void TM11_sinLaMonedaPedidaUsaMonedasMenoresAntesQueRomperUnaMayor() {
        // 1 PO sin oro: entrega 10 PP y el platino queda entero.
        Payment p = PaymentCalculator.pay(c(1, 0, 10, 0), c(0, 1, 0, 0));
        assertThat(p.balance()).isEqualTo(c(1, 0, 0, 0));
        // 15 PP sin plata: entrega 1 PO, falta 5 PP; rompe otra PO y recibe 5 PP de vuelto.
        Payment q = PaymentCalculator.pay(c(0, 3, 0, 0), c(0, 0, 15, 0));
        assertThat(q.balance()).isEqualTo(c(0, 1, 5, 0));
        assertThat(q.delta()).isEqualTo(new CoinDelta(0, -2, 5, 0));
    }

    @Test
    void TM12_rompeLaMonedaMasChicaQueCubreYElVueltoBajaEnCascada() {
        // 5 PC con 1 PO: vuelto de 95 PC = 9 PP y 5 PC.
        assertThat(PaymentCalculator.pay(c(0, 1, 0, 0), c(0, 0, 0, 5)).balance()).isEqualTo(c(0, 0, 9, 5));
        // 1 PC con 1 PT: vuelto de 999 PC = 9 PO, 9 PP y 9 PC.
        assertThat(PaymentCalculator.pay(c(1, 0, 0, 0), c(0, 0, 0, 1)).balance()).isEqualTo(c(0, 9, 9, 9));
        // Con PT y PO disponibles, rompe la PO (la más chica que alcanza), no el PT.
        assertThat(PaymentCalculator.pay(c(1, 1, 0, 0), c(0, 0, 0, 5)).balance()).isEqualTo(c(1, 0, 9, 5));
        // Usa 2 PP y después rompe 1 PO para los 5 PC que faltan.
        assertThat(PaymentCalculator.pay(c(0, 1, 2, 3), c(0, 0, 0, 28)).balance()).isEqualTo(c(0, 0, 9, 5));
    }

    @Test
    void TM13_pagaMontosMixtos() {
        Payment p = PaymentCalculator.pay(c(2, 15, 8, 4), c(1, 5, 0, 10));
        // 1 PT y 5 PO exactos. De los 10 PC usa los 4 que hay; para los 6 restantes rompe 1 PP
        // (la moneda más chica que los cubre) y quedan 4 PC de vuelto.
        assertThat(p.balance().toCopper()).isEqualTo(c(2, 15, 8, 4).toCopper() - 1510);
        assertThat(p.balance()).isEqualTo(c(1, 10, 7, 4));
    }

    @Test
    void TM14_fondosJustosOInsuficientes() {
        assertThat(PaymentCalculator.pay(c(0, 1, 2, 3), c(0, 0, 0, 123)).balance()).isEqualTo(Coins.ZERO);
        assertThatThrownBy(() -> PaymentCalculator.pay(c(0, 1, 2, 3), c(0, 0, 0, 124)))
                .isInstanceOf(MoneyException.class)
                .extracting(e -> ((MoneyException) e).code()).isEqualTo(MoneyException.INSUFFICIENT_FUNDS);
        assertThatThrownBy(() -> PaymentCalculator.pay(Coins.ZERO, c(0, 0, 0, 1)))
                .extracting(e -> ((MoneyException) e).code()).isEqualTo(MoneyException.INSUFFICIENT_FUNDS);
        assertThatThrownBy(() -> PaymentCalculator.pay(c(1, 0, 0, 0), Coins.ZERO))
                .extracting(e -> ((MoneyException) e).code()).isEqualTo(MoneyException.ZERO_AMOUNT);
    }

    @Test
    void TM15_cantidadesGrandesSinDesbordar() {
        Coins big = c(MoneyLimits.MAX_COINS, MoneyLimits.MAX_COINS, MoneyLimits.MAX_COINS, MoneyLimits.MAX_COINS);
        Payment p = PaymentCalculator.pay(big, c(0, 0, 0, MoneyLimits.MAX_OPERATION_CP));
        assertThat(p.balance().toCopper()).isEqualTo(big.toCopper() - MoneyLimits.MAX_OPERATION_CP);
        assertThat(p.balance().pc()).isZero();
    }

    @Test
    void TM16_propiedadSiempreConservaElValorYNuncaDejaNegativos() {
        SplittableRandom rnd = new SplittableRandom(20261210);
        for (int i = 0; i < 20_000; i++) {
            Coins balance = c(rnd.nextLong(4), rnd.nextLong(30), rnd.nextLong(30), rnd.nextLong(30));
            Coins request = c(rnd.nextLong(2), rnd.nextLong(20), rnd.nextLong(20), rnd.nextLong(20));
            if (request.isZero()) {
                continue;
            }
            if (balance.toCopper() < request.toCopper()) {
                assertThatThrownBy(() -> PaymentCalculator.pay(balance, request)).isInstanceOf(MoneyException.class);
                continue;
            }
            Payment p = PaymentCalculator.pay(balance, request);
            assertThat(p.balance().toCopper()).as("%s - %s", balance, request)
                    .isEqualTo(balance.toCopper() - request.toCopper());
            assertThat(p.delta().toCopper()).isEqualTo(-request.toCopper());
            assertThat(balance.apply(p.delta())).isEqualTo(p.balance());
            // Determinista.
            assertThat(PaymentCalculator.pay(balance, request)).isEqualTo(p);
        }
    }
}
