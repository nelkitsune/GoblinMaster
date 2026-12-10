package ar.utn.tup.goblinmaster.dice.engine;

import ar.utn.tup.goblinmaster.dice.engine.DiceFormula.ConstantTerm;
import ar.utn.tup.goblinmaster.dice.engine.DiceFormula.DiceTerm;
import ar.utn.tup.goblinmaster.dice.engine.DiceFormula.Keep;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** DE-01..04 (Etapa 4 de la reforma): el parser reconoce solo su gramática y respeta los topes. */
class DiceFormulaParserTest {

    @ParameterizedTest(name = "{0} → {1}")
    @CsvSource(delimiter = '|', value = {
            "1d20|1d20", "2d6+3|2d6+3", "4d8 + 2|4d8+2", "1d100|1d100", "d20|1d20", "d%|1d100", "3D6|3d6",
            "2d20kh1|2d20kh1", "2d20KL1+5|2d20kl1+5", "4d6kh3|4d6kh3", "-1d4+2|-1d4+2", "+5|5",
            "1d20 + 1d4 - 1|1d20+1d4-1", "  1d8\t+ 1  |1d8+1", "0|0", "1d20-0|1d20-0"
    })
    void DE01_aceptaLasFormasValidasYLasNormaliza(String input, String normalized) {
        assertThat(DiceFormulaParser.parse(input).normalized()).isEqualTo(normalized);
    }

    @Test
    void DE02_armaLosTerminosConSignoYConservacion() {
        DiceFormula f = DiceFormulaParser.parse("2d20kh1-1d4+3");
        assertThat(f.terms()).containsExactly(
                new DiceTerm(1, 2, 20, Keep.HIGHEST, 1),
                new DiceTerm(-1, 1, 4, null, 0),
                new ConstantTerm(1, 3));
        assertThat(f.diceCount()).isEqualTo(3);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "", "   ", "1d20;DROP TABLE users", "2**3", "Math.random()", "1d20+", "1d20++2", "d", "1d", "dd6",
            "1d20*2", "1d20/2", "(1d6)", "1d6k", "1d6kx1", "4d6kh", "1d20 5", "abc", "1e3", "1d6!", "1d6r1",
            "１d6", "1d６", "٣d6", "1d20 #comentario", "${jndi:ldap://x}", "<script>", "1d20\n+1"
    })
    void DE03_rechazaLoQueNoEsSuGramatica(String input) {
        assertThatThrownBy(() -> DiceFormulaParser.parse(input)).isInstanceOf(DiceFormulaException.class);
    }

    @ParameterizedTest(name = "{0} → {1}")
    @CsvSource({
            "0d6,diceCount", "101d6,diceCount", "1d1,sides", "1d1001,sides", "1d0,sides",
            "4d6kh5,keepRange", "4d6kl0,keepRange", "10001,constantRange", "9999999,numberTooLarge",
            "100d6+100d6+1d6,tooManyDice", "99999d6,diceCount", "1234567d6,numberTooLarge", "1d20 +,incomplete", "1d20+x,unexpected"
    })
    void DE04_respetaLosTopes(String input, String code) {
        assertThatThrownBy(() -> DiceFormulaParser.parse(input))
                .isInstanceOfSatisfying(DiceFormulaException.class, e -> assertThat(e.code()).isEqualTo(code));
    }

    @Test
    void DE04b_topesDeLargoYDeTerminos() {
        assertThatThrownBy(() -> DiceFormulaParser.parse("1".repeat(101)))
                .isInstanceOfSatisfying(DiceFormulaException.class, e -> assertThat(e.code()).isEqualTo("tooLong"));
        assertThatThrownBy(() -> DiceFormulaParser.parse("1+".repeat(20) + "1"))
                .isInstanceOfSatisfying(DiceFormulaException.class, e -> assertThat(e.code()).isEqualTo("tooManyTerms"));
        assertThat(DiceFormulaParser.parse("1+".repeat(19) + "1").terms()).hasSize(20);
        assertThat(DiceFormulaParser.parse("100d6+100d6").diceCount()).isEqualTo(200);
    }
}
