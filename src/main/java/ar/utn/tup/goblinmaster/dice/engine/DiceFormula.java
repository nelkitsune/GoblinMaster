package ar.utn.tup.goblinmaster.dice.engine;

import java.util.List;

/**
 * Fórmula ya interpretada: una suma de términos con signo. Solo hay dos clases de término (dados
 * y constantes), así que no hay nada que "ejecutar": el tirador recorre esta lista.
 */
public record DiceFormula(List<Term> terms) {

    public sealed interface Term permits DiceTerm, ConstantTerm {
        /** +1 o -1. */
        int sign();
    }

    /** Quedarse con los mayores (kh) o los menores (kl). */
    public enum Keep { HIGHEST, LOWEST }

    /** {@code count}d{@code sides}, opcionalmente quedándose con {@code keepCount} dados. */
    public record DiceTerm(int sign, int count, int sides, Keep keep, int keepCount) implements Term {}

    public record ConstantTerm(int sign, int value) implements Term {}

    public int diceCount() {
        return terms.stream().mapToInt(t -> t instanceof DiceTerm d ? d.count() : 0).sum();
    }

    /** Forma canónica: "2d20kh1+1d4-3". */
    public String normalized() {
        StringBuilder sb = new StringBuilder();
        for (Term t : terms) {
            if (!sb.isEmpty() || t.sign() < 0) sb.append(t.sign() < 0 ? '-' : '+');
            switch (t) {
                case DiceTerm d -> {
                    sb.append(d.count()).append('d').append(d.sides());
                    if (d.keep() != null) sb.append(d.keep() == Keep.HIGHEST ? "kh" : "kl").append(d.keepCount());
                }
                case ConstantTerm c -> sb.append(c.value());
            }
        }
        return sb.toString();
    }
}
