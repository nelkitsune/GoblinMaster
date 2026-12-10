package ar.utn.tup.goblinmaster.treasury.money;

import java.math.BigDecimal;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * Convierte lo que escribe el usuario en monedas exactas. Cada denominación trae una cantidad
 * decimal como texto ("175,5" o "175.5"). La parte entera queda en esa denominación y los
 * decimales bajan a las menores: 175,5 PO = 175 PO y 5 PP; 2,75 PT = 2 PT, 7 PO y 5 PP.
 * Nunca se redondea: si sobran decimales (1,55 PP) es un error. Nunca se sube de denominación:
 * 15 PP siguen siendo 15 PP. El texto se lee con {@link BigDecimal}; no hay punto flotante.
 */
public final class CoinAmountParser {

    /** Solo dígitos y, opcionalmente, una coma o un punto con decimales. Sin signo ni exponente. */
    private static final Pattern NUMBER = Pattern.compile("\\d{1,19}(?:[.,]\\d{1,19})?");

    private static final BigDecimal MAX = BigDecimal.valueOf(MoneyLimits.MAX_OPERATION_CP);

    private CoinAmountParser() {
    }

    /**
     * @param amounts una cantidad por denominación; las vacías o nulas no cuentan
     * @return las monedas, con al menos una mayor que cero
     * @throws MoneyException si una cantidad no es válida, el total es cero o pasa el tope
     */
    public static Coins parse(Map<Denomination, String> amounts) {
        Coins total = Coins.ZERO;
        long totalCopper = 0;
        for (Denomination d : Denomination.values()) {
            String raw = amounts == null ? null : amounts.get(d);
            if (raw == null || raw.isBlank()) {
                continue;
            }
            Coins part = parse(d, raw);
            total = total.plus(part);
            totalCopper = Math.addExact(totalCopper, part.toCopper());
            if (totalCopper > MoneyLimits.MAX_OPERATION_CP) {
                throw new MoneyException(MoneyException.AMOUNT_TOO_LARGE);
            }
        }
        if (total.isZero()) {
            throw new MoneyException(MoneyException.ZERO_AMOUNT);
        }
        return total;
    }

    /** Una sola cantidad en una denominación. Puede dar cero ("0" o "0,0"). */
    public static Coins parse(Denomination d, String raw) {
        String text = raw.strip();
        if (!NUMBER.matcher(text).matches()) {
            throw new MoneyException(MoneyException.INVALID_AMOUNT, d.name());
        }
        BigDecimal value = new BigDecimal(text.replace(',', '.')).stripTrailingZeros();
        if (value.scale() > d.maxDecimals()) {
            throw new MoneyException(MoneyException.TOO_MANY_DECIMALS, d.name(), d.maxDecimals());
        }
        BigDecimal copper = value.multiply(BigDecimal.valueOf(d.copper()));
        if (copper.compareTo(MAX) > 0) {
            throw new MoneyException(MoneyException.AMOUNT_TOO_LARGE);
        }
        // Es entero: la escala ya se controló contra los decimales de la denominación.
        long cp = copper.longValueExact();
        long whole = cp / d.copper();
        Coins out = Coins.of(d, whole);
        Denomination lower = d.lower();
        return lower == null ? out : out.plus(Coins.expandDown(cp - whole * d.copper(), lower));
    }
}
