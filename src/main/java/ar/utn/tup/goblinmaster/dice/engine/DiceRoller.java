package ar.utn.tup.goblinmaster.dice.engine;

import ar.utn.tup.goblinmaster.dice.engine.DiceFormula.ConstantTerm;
import ar.utn.tup.goblinmaster.dice.engine.DiceFormula.DiceTerm;
import ar.utn.tup.goblinmaster.dice.engine.DiceFormula.Keep;
import ar.utn.tup.goblinmaster.dice.engine.DiceFormula.Term;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.random.RandomGenerator;
import java.util.stream.IntStream;

/**
 * Tira una fórmula ya interpretada y arma el desglose. El generador se inyecta: en producción es
 * un SecureRandom; en los tests, uno con semilla.
 */
public class DiceRoller {

    /** 10 para todos + 10 propios + el atributo, con margen. */
    public static final int MAX_MODIFIERS = 25;
    public static final int MAX_MODIFIER_VALUE = 10_000;

    private final RandomGenerator random;

    public DiceRoller(RandomGenerator random) {
        this.random = random;
    }

    /** Un sumando con nombre: "+4 mascota atenta", "-5 distraído", "+3 Percepción". */
    public record Modifier(String label, int value) {}

    /**
     * Parte del desglose. Para los dados: cantidad, caras, valores, cuáles se conservan y subtotal.
     * Para las constantes y los modificadores: su valor (con signo) y, si tiene, la etiqueta.
     */
    public record Part(String kind, Integer count, Integer sides, String keep, Integer keepCount,
                       int[] rolls, boolean[] kept, int value, String label) {
        public static final String DICE = "DICE";
        public static final String CONSTANT = "CONSTANT";
        public static final String MODIFIER = "MODIFIER";
    }

    /** Resultado: total, la expresión completa que se tiró y el desglose. */
    public record Outcome(int total, String formula, List<Part> parts) {}

    public Outcome roll(DiceFormula formula, List<Modifier> modifiers) {
        List<Modifier> mods = modifiers == null ? List.of() : modifiers;
        if (mods.size() > MAX_MODIFIERS) throw new DiceFormulaException("tooManyModifiers", MAX_MODIFIERS);
        List<Part> parts = new ArrayList<>();
        long total = 0;
        for (Term t : formula.terms()) {
            Part p = switch (t) {
                case DiceTerm d -> rollDice(d);
                case ConstantTerm c -> new Part(Part.CONSTANT, null, null, null, null, null, null, c.sign() * c.value(), null);
            };
            parts.add(p);
            total += p.value();
        }
        StringBuilder expr = new StringBuilder(formula.normalized());
        for (Modifier m : mods) {
            if (Math.abs(m.value()) > MAX_MODIFIER_VALUE) throw new DiceFormulaException("modifierRange", MAX_MODIFIER_VALUE);
            if (m.value() == 0) continue;
            parts.add(new Part(Part.MODIFIER, null, null, null, null, null, null, m.value(), m.label()));
            expr.append(m.value() < 0 ? '-' : '+').append(Math.abs(m.value()));
            total += m.value();
        }
        return new Outcome(Math.toIntExact(total), expr.toString(), List.copyOf(parts));
    }

    private Part rollDice(DiceTerm d) {
        int[] rolls = new int[d.count()];
        for (int i = 0; i < rolls.length; i++) rolls[i] = random.nextInt(1, d.sides() + 1);
        boolean[] kept = new boolean[rolls.length];
        if (d.keep() == null) {
            Arrays.fill(kept, true);
        } else {
            // Se conservan los keepCount mayores (o menores); ante empates, los primeros.
            Comparator<Integer> order = Comparator.comparingInt(i -> rolls[i]);
            if (d.keep() == Keep.HIGHEST) order = order.reversed();
            IntStream.range(0, rolls.length).boxed()
                    .sorted(order.thenComparingInt(i -> i))
                    .limit(d.keepCount())
                    .forEach(i -> kept[i] = true);
        }
        int sum = 0;
        for (int i = 0; i < rolls.length; i++) if (kept[i]) sum += rolls[i];
        String keep = d.keep() == null ? null : d.keep() == Keep.HIGHEST ? "kh" : "kl";
        return new Part(Part.DICE, d.count(), d.sides(), keep, d.keep() == null ? null : d.keepCount(),
                rolls, kept, d.sign() * sum, null);
    }
}
