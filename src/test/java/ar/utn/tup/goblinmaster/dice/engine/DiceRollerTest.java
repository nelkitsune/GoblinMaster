package ar.utn.tup.goblinmaster.dice.engine;

import ar.utn.tup.goblinmaster.dice.engine.DiceRoller.Modifier;
import ar.utn.tup.goblinmaster.dice.engine.DiceRoller.Outcome;
import ar.utn.tup.goblinmaster.dice.engine.DiceRoller.Part;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.SplittableRandom;
import java.util.random.RandomGenerator;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** DE-05..08 (Etapa 4 de la reforma): tiradas, desglose y modificadores. */
class DiceRollerTest {

    /** Generador que devuelve una secuencia fija (en rango [origen, límite)). */
    private static RandomGenerator fixed(int... values) {
        return new RandomGenerator() {
            int i = 0;
            @Override public long nextLong() { throw new UnsupportedOperationException(); }
            @Override public int nextInt(int origin, int bound) { return values[i++ % values.length]; }
        };
    }

    @Test
    void DE05_sumaDadosConstantesYModificadoresConSuDesglose() {
        Outcome o = new DiceRoller(fixed(14, 3, 5)).roll(DiceFormulaParser.parse("1d20+2d6-1"),
                List.of(new Modifier("distraído", -5), new Modifier("mascota atenta", 4), new Modifier("nada", 0)));
        assertThat(o.total()).isEqualTo(14 + 3 + 5 - 1 - 5 + 4);
        assertThat(o.formula()).isEqualTo("1d20+2d6-1-5+4");
        assertThat(o.parts()).extracting(Part::kind).containsExactly("DICE", "DICE", "CONSTANT", "MODIFIER", "MODIFIER");
        assertThat(o.parts().get(1).rolls()).containsExactly(3, 5);
        assertThat(o.parts().get(3).label()).isEqualTo("distraído");
        assertThat(o.parts().get(3).value()).isEqualTo(-5);
    }

    @Test
    void DE06_conservaLosMayoresOLosMenoresYMarcaLosDescartados() {
        Outcome adv = new DiceRoller(fixed(7, 18)).roll(DiceFormulaParser.parse("2d20kh1"), List.of());
        assertThat(adv.total()).isEqualTo(18);
        assertThat(adv.parts().get(0).kept()).containsExactly(false, true);

        Outcome dis = new DiceRoller(fixed(7, 18)).roll(DiceFormulaParser.parse("2d20kl1"), List.of());
        assertThat(dis.total()).isEqualTo(7);

        // Empate: se conserva el primero.
        Outcome stats = new DiceRoller(fixed(4, 4, 1, 6)).roll(DiceFormulaParser.parse("4d6kh3"), List.of());
        assertThat(stats.total()).isEqualTo(14);
        assertThat(stats.parts().get(0).kept()).containsExactly(true, true, false, true);

        Outcome neg = new DiceRoller(fixed(2)).roll(DiceFormulaParser.parse("10-1d4"), List.of());
        assertThat(neg.total()).isEqualTo(8);
        assertThat(neg.parts().get(1).value()).isEqualTo(-2);
    }

    @Test
    void DE07_conUnGeneradorRealLosValoresQuedanEnRangoYSalenTodasLasCaras() {
        DiceRoller roller = new DiceRoller(new SplittableRandom(42));
        Set<Integer> seen = new HashSet<>();
        for (int i = 0; i < 200; i++) {
            Outcome o = roller.roll(DiceFormulaParser.parse("10d6"), List.of());
            int[] rolls = o.parts().get(0).rolls();
            assertThat(Arrays.stream(rolls).allMatch(v -> v >= 1 && v <= 6)).isTrue();
            assertThat(o.total()).isEqualTo(Arrays.stream(rolls).sum());
            Arrays.stream(rolls).forEach(seen::add);
        }
        assertThat(seen).containsExactlyInAnyOrder(1, 2, 3, 4, 5, 6);

        Outcome a = new DiceRoller(new SplittableRandom(7)).roll(DiceFormulaParser.parse("3d100"), List.of());
        Outcome b = new DiceRoller(new SplittableRandom(7)).roll(DiceFormulaParser.parse("3d100"), List.of());
        assertThat(a.parts().get(0).rolls()).containsExactly(b.parts().get(0).rolls());
    }

    @Test
    void DE08_limitaLosModificadores() {
        DiceRoller roller = new DiceRoller(new SplittableRandom(1));
        DiceFormula f = DiceFormulaParser.parse("1d20");
        assertThatThrownBy(() -> roller.roll(f, List.of(new Modifier("x", 10_001))))
                .isInstanceOfSatisfying(DiceFormulaException.class, e -> assertThat(e.code()).isEqualTo("modifierRange"));
        List<Modifier> many = java.util.stream.IntStream.range(0, 26).mapToObj(i -> new Modifier("m", 1)).toList();
        assertThatThrownBy(() -> roller.roll(f, many))
                .isInstanceOfSatisfying(DiceFormulaException.class, e -> assertThat(e.code()).isEqualTo("tooManyModifiers"));
    }
}
