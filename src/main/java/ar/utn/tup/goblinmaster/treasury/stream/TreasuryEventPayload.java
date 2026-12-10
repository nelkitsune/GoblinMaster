package ar.utn.tup.goblinmaster.treasury.stream;

import java.util.List;

/**
 * Lo que recibe un suscriptor: solo los ids que puede ver. Sin montos ni nombres; el cliente
 * vuelve a pedir el resumen o el historial, que aplican todos los permisos.
 *
 * @param movementId null si el suscriptor no puede ver el movimiento (por ejemplo, un robo oculto:
 *                   el jugador se entera de que cambió su saldo, pero no de por qué)
 */
public record TreasuryEventPayload(List<Long> walletIds, Long movementId) {
}
