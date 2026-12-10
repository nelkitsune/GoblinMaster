package ar.utn.tup.goblinmaster.dice.engine;

import ar.utn.tup.goblinmaster.dice.engine.DiceFormula.ConstantTerm;
import ar.utn.tup.goblinmaster.dice.engine.DiceFormula.DiceTerm;
import ar.utn.tup.goblinmaster.dice.engine.DiceFormula.Keep;
import ar.utn.tup.goblinmaster.dice.engine.DiceFormula.Term;

import java.util.ArrayList;
import java.util.List;

/**
 * Parser controlado de fórmulas de dados, escrito a mano (descendente recursivo). No usa eval,
 * ScriptEngine ni nada que ejecute la entrada: solo reconoce esta gramática y rechaza el resto.
 *
 * <pre>
 * expr := term (('+' | '-') term)*         (el primer término puede llevar signo)
 * term := INT
 *       | [INT] ('d' | 'D') (INT | '%') [('kh' | 'kl') INT]
 * </pre>
 *
 * Los espacios se ignoran. "d20" es "1d20" y "d%" es "d100". Los topes evitan tiradas que
 * consuman recursos de más.
 */
public final class DiceFormulaParser {

    public static final int MAX_LENGTH = 100;
    public static final int MAX_TERMS = 20;
    public static final int MAX_DICE_PER_TERM = 100;
    public static final int MAX_TOTAL_DICE = 200;
    public static final int MIN_SIDES = 2;
    public static final int MAX_SIDES = 1000;
    public static final int MAX_CONSTANT = 10_000;

    private final String src;
    private int pos;

    private DiceFormulaParser(String src) {
        this.src = src;
    }

    public static DiceFormula parse(String formula) {
        if (formula == null || formula.isBlank()) throw new DiceFormulaException("empty");
        if (formula.length() > MAX_LENGTH) throw new DiceFormulaException("tooLong", MAX_LENGTH);
        return new DiceFormulaParser(formula).expr();
    }

    private DiceFormula expr() {
        List<Term> terms = new ArrayList<>();
        skipSpaces();
        int sign = 1;
        if (peek() == '+' || peek() == '-') {
            sign = next() == '-' ? -1 : 1;
            skipSpaces();
        }
        terms.add(term(sign));
        skipSpaces();
        while (!atEnd()) {
            char op = peek();
            if (op != '+' && op != '-') throw unexpected();
            next();
            skipSpaces();
            if (atEnd()) throw new DiceFormulaException("incomplete");
            terms.add(term(op == '-' ? -1 : 1));
            if (terms.size() > MAX_TERMS) throw new DiceFormulaException("tooManyTerms", MAX_TERMS);
            skipSpaces();
        }
        DiceFormula f = new DiceFormula(List.copyOf(terms));
        if (f.diceCount() > MAX_TOTAL_DICE) throw new DiceFormulaException("tooManyDice", MAX_TOTAL_DICE);
        return f;
    }

    private Term term(int sign) {
        int start = pos;
        Integer count = isDigit(peek()) ? integer() : null;
        if (peek() != 'd' && peek() != 'D') {
            if (count == null) throw unexpected();
            if (count > MAX_CONSTANT) throw new DiceFormulaException("constantRange", MAX_CONSTANT);
            return new ConstantTerm(sign, count);
        }
        next(); // la d
        int dice = count == null ? 1 : count;
        if (dice < 1 || dice > MAX_DICE_PER_TERM) throw new DiceFormulaException("diceCount", MAX_DICE_PER_TERM, start + 1);
        int sides;
        if (peek() == '%') {
            next();
            sides = 100;
        } else if (isDigit(peek())) {
            sides = integer();
        } else {
            throw unexpected();
        }
        if (sides < MIN_SIDES || sides > MAX_SIDES) throw new DiceFormulaException("sides", MIN_SIDES, MAX_SIDES);
        Keep keep = null;
        int keepCount = 0;
        if (peek() == 'k' || peek() == 'K') {
            next();
            char mode = Character.toLowerCase(peek());
            if (mode != 'h' && mode != 'l') throw unexpected();
            next();
            if (!isDigit(peek())) throw unexpected();
            keepCount = integer();
            if (keepCount < 1 || keepCount > dice) throw new DiceFormulaException("keepRange", dice);
            keep = mode == 'h' ? Keep.HIGHEST : Keep.LOWEST;
        }
        return new DiceTerm(sign, dice, sides, keep, keepCount);
    }

    /** Entero sin signo; se corta antes de desbordar (los topes son mucho menores). */
    private int integer() {
        long value = 0;
        int digits = 0;
        while (isDigit(peek())) {
            value = value * 10 + (next() - '0');
            if (++digits > 6) throw new DiceFormulaException("numberTooLarge");
        }
        return (int) value;
    }

    private DiceFormulaException unexpected() {
        if (atEnd()) return new DiceFormulaException("incomplete");
        return new DiceFormulaException("unexpected", String.valueOf(src.charAt(pos)), pos + 1);
    }

    private void skipSpaces() {
        while (!atEnd() && (src.charAt(pos) == ' ' || src.charAt(pos) == '\t')) pos++;
    }

    private boolean atEnd() {
        return pos >= src.length();
    }

    private char peek() {
        return atEnd() ? '\0' : src.charAt(pos);
    }

    private char next() {
        return src.charAt(pos++);
    }

    /** Solo los dígitos ASCII: Character.isDigit aceptaría dígitos de otras escrituras. */
    private static boolean isDigit(char c) {
        return c >= '0' && c <= '9';
    }
}
