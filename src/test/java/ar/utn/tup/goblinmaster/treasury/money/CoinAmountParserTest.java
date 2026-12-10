package ar.utn.tup.goblinmaster.treasury.money;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.EnumMap;
import java.util.Map;

import static ar.utn.tup.goblinmaster.treasury.money.Denomination.PC;
import static ar.utn.tup.goblinmaster.treasury.money.Denomination.PO;
import static ar.utn.tup.goblinmaster.treasury.money.Denomination.PP;
import static ar.utn.tup.goblinmaster.treasury.money.Denomination.PT;
import static org.assertj.core.api.Assertions.assertThat;

/** TM-01..08: lectura de cantidades y conversión de los decimales hacia abajo. */
class CoinAmountParserTest {

    private static Map<Denomination, String> amounts(Object... pairs) {
        Map<Denomination, String> m = new EnumMap<>(Denomination.class);
        for (int i = 0; i < pairs.length; i += 2) {
            m.put((Denomination) pairs[i], (String) pairs[i + 1]);
        }
        return m;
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
    void TM01_losEjemplosDelPedidoBajanLosDecimalesALasMonedasMenores() {
        assertThat(CoinAmountParser.parse(amounts(PO, "175.5"))).isEqualTo(new Coins(0, 175, 5, 0));
        assertThat(CoinAmountParser.parse(amounts(PO, "1,5"))).isEqualTo(new Coins(0, 1, 5, 0));
        assertThat(CoinAmountParser.parse(amounts(PT, "2.75"))).isEqualTo(new Coins(2, 7, 5, 0));
        assertThat(CoinAmountParser.parse(amounts(PT, "0.001"))).isEqualTo(new Coins(0, 0, 0, 1));
        assertThat(CoinAmountParser.parse(amounts(PO, "0.07"))).isEqualTo(new Coins(0, 0, 0, 7));
        assertThat(CoinAmountParser.parse(amounts(PP, "3.4"))).isEqualTo(new Coins(0, 0, 3, 4));
    }

    @Test
    void TM02_losEnterosNuncaSubenDeDenominacion() {
        // 15 PP no se convierten en 1 PO y 5 PP: se guardan como monedas físicas.
        assertThat(CoinAmountParser.parse(amounts(PP, "15"))).isEqualTo(new Coins(0, 0, 15, 0));
        assertThat(CoinAmountParser.parse(amounts(PC, "2345"))).isEqualTo(new Coins(0, 0, 0, 2345));
        assertThat(CoinAmountParser.parse(amounts(PO, "15"))).isEqualTo(new Coins(0, 15, 0, 0));
    }

    @Test
    void TM03_variasDenominacionesSeSumanSinNormalizar() {
        Coins c = CoinAmountParser.parse(amounts(PT, "2", PO, "15.5", PP, "8", PC, "4"));
        assertThat(c).isEqualTo(new Coins(2, 15, 13, 4));
        assertThat(c.toCopper()).isEqualTo(2000 + 1500 + 130 + 4);
        // Las vacías no cuentan.
        assertThat(CoinAmountParser.parse(amounts(PT, "", PO, "  ", PC, "1"))).isEqualTo(new Coins(0, 0, 0, 1));
    }

    @Test
    void TM04_losCerosALaDerechaNoCuentanComoDecimales() {
        assertThat(CoinAmountParser.parse(amounts(PC, "12.000"))).isEqualTo(new Coins(0, 0, 0, 12));
        assertThat(CoinAmountParser.parse(amounts(PP, "1.50"))).isEqualTo(new Coins(0, 0, 1, 5));
        assertThat(CoinAmountParser.parse(amounts(PO, "100"))).isEqualTo(new Coins(0, 100, 0, 0));
    }

    @Test
    void TM05_masDecimalesDeLosQueAdmiteLaMonedaEsUnErrorYNuncaSeRedondea() {
        assertThat(codeOf(() -> CoinAmountParser.parse(amounts(PP, "1.55")))).isEqualTo(MoneyException.TOO_MANY_DECIMALS);
        assertThat(codeOf(() -> CoinAmountParser.parse(amounts(PC, "0.5")))).isEqualTo(MoneyException.TOO_MANY_DECIMALS);
        assertThat(codeOf(() -> CoinAmountParser.parse(amounts(PO, "1.001")))).isEqualTo(MoneyException.TOO_MANY_DECIMALS);
        assertThat(codeOf(() -> CoinAmountParser.parse(amounts(PT, "1.0001")))).isEqualTo(MoneyException.TOO_MANY_DECIMALS);
        MoneyException e = (MoneyException) org.assertj.core.api.Assertions.catchThrowable(
                () -> CoinAmountParser.parse(amounts(PP, "1.55")));
        assertThat(e.args()).containsExactly("PP", 1);
    }

    @ParameterizedTest
    @ValueSource(strings = {"-1", "+1", "1e3", "1.", ".5", "1,5,0", "abc", "1 000", "0x10", "1.5.0", "١٢"})
    void TM06_soloSeAceptanNumerosPositivosSimples(String raw) {
        assertThat(codeOf(() -> CoinAmountParser.parse(amounts(PO, raw)))).isEqualTo(MoneyException.INVALID_AMOUNT);
    }

    @Test
    void TM07_ceroONadaEsUnError() {
        assertThat(codeOf(() -> CoinAmountParser.parse(amounts(PO, "0")))).isEqualTo(MoneyException.ZERO_AMOUNT);
        assertThat(codeOf(() -> CoinAmountParser.parse(amounts(PO, "0,00", PC, "0")))).isEqualTo(MoneyException.ZERO_AMOUNT);
        assertThat(codeOf(() -> CoinAmountParser.parse(amounts()))).isEqualTo(MoneyException.ZERO_AMOUNT);
        assertThat(codeOf(() -> CoinAmountParser.parse(null))).isEqualTo(MoneyException.ZERO_AMOUNT);
    }

    @Test
    void TM08_cantidadesGrandesHastaElTopeYNadaMas() {
        // Justo en el tope: 10^12 PT = 10^15 PC.
        Coins max = CoinAmountParser.parse(amounts(PT, "1000000000000"));
        assertThat(max.toCopper()).isEqualTo(MoneyLimits.MAX_OPERATION_CP);

        assertThat(codeOf(() -> CoinAmountParser.parse(amounts(PT, "1000000000000.001"))))
                .isEqualTo(MoneyException.AMOUNT_TOO_LARGE);
        // La suma de varias denominaciones también se controla.
        assertThat(codeOf(() -> CoinAmountParser.parse(amounts(PT, "1000000000000", PC, "1"))))
                .isEqualTo(MoneyException.AMOUNT_TOO_LARGE);
        // 19 dígitos no desbordan: BigDecimal lo lee y el tope lo frena.
        assertThat(codeOf(() -> CoinAmountParser.parse(amounts(PC, "9999999999999999999"))))
                .isEqualTo(MoneyException.AMOUNT_TOO_LARGE);
        // Precisión exacta en el límite de los decimales con números grandes.
        assertThat(CoinAmountParser.parse(amounts(PO, "9999999999999.99")))
                .isEqualTo(new Coins(0, 9_999_999_999_999L, 9, 9));
    }
}
