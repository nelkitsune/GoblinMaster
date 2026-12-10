package ar.utn.tup.goblinmaster.treasury;

import ar.utn.tup.goblinmaster.common.exception.BadRequestException;
import ar.utn.tup.goblinmaster.common.exception.ConflictException;
import ar.utn.tup.goblinmaster.common.i18n.Messages;
import ar.utn.tup.goblinmaster.treasury.money.Denomination;
import ar.utn.tup.goblinmaster.treasury.money.MoneyException;

import java.util.Arrays;

/** Traduce los errores de la lógica monetaria a respuestas HTTP con el mensaje en el idioma pedido. */
final class TreasuryErrors {

    private TreasuryErrors() {
    }

    /** Fondos insuficientes es un conflicto con el estado actual (409); el resto, datos inválidos (400). */
    static RuntimeException translate(MoneyException e) {
        Object[] args = Arrays.stream(e.args()).map(TreasuryErrors::coinName).toArray();
        String message = Messages.t("error.treasury." + e.code(), args);
        return MoneyException.INSUFFICIENT_FUNDS.equals(e.code())
                ? new ConflictException(message)
                : new BadRequestException(message);
    }

    /** "PO" pasa a la abreviatura del idioma ("gp" en inglés). El resto de los argumentos, igual. */
    private static Object coinName(Object arg) {
        if (arg instanceof String s) {
            for (Denomination d : Denomination.values()) {
                if (d.name().equals(s)) {
                    return Messages.t("treasury.coin." + s);
                }
            }
        }
        return arg;
    }
}
