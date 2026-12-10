package ar.utn.tup.goblinmaster.dice.engine;

/**
 * Fórmula inválida. Lleva la clave del mensaje ({@code error.dice.<code>}) y sus argumentos para
 * que la capa web lo traduzca; el motor no depende de Spring ni de los mensajes.
 */
public class DiceFormulaException extends RuntimeException {

    private final String code;
    private final transient Object[] args;

    public DiceFormulaException(String code, Object... args) {
        super(code);
        this.code = code;
        this.args = args;
    }

    public String code() {
        return code;
    }

    public Object[] args() {
        return args.clone();
    }
}
