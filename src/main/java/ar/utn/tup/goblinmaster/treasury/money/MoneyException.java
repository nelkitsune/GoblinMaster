package ar.utn.tup.goblinmaster.treasury.money;

/**
 * Operación monetaria inválida. Lleva la clave del mensaje ({@code error.treasury.<code>}) y sus
 * argumentos para que la capa web lo traduzca; la lógica monetaria no depende de Spring.
 * {@link #INSUFFICIENT_FUNDS} es el único caso que la capa web responde con 409; el resto, 400.
 */
public class MoneyException extends RuntimeException {

    public static final String INVALID_AMOUNT = "invalidAmount";
    public static final String TOO_MANY_DECIMALS = "tooManyDecimals";
    public static final String ZERO_AMOUNT = "zeroAmount";
    public static final String AMOUNT_TOO_LARGE = "amountTooLarge";
    public static final String WALLET_LIMIT = "walletLimit";
    public static final String INSUFFICIENT_FUNDS = "insufficientFunds";
    public static final String SAME_DENOMINATION = "sameDenomination";
    public static final String EXCHANGE_TOO_SMALL = "exchangeTooSmall";

    private final String code;
    private final transient Object[] args;

    public MoneyException(String code, Object... args) {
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
