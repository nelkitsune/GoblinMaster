package ar.utn.tup.goblinmaster.treasury;

/**
 * DEPOSIT: entra dinero a un monedero. WITHDRAWAL: sale. TRANSFER: de un monedero a otro.
 * EXCHANGE: cambio de monedas dentro de un monedero. ADJUSTMENT: ingreso o egreso administrativo
 * del director. CORRECTION: deshace por valor otro movimiento (solo el director). THEFT: un robo
 * que registra el director; si el jugador no se da cuenta, queda oculto para los jugadores.
 */
public enum MovementType {
    DEPOSIT,
    WITHDRAWAL,
    TRANSFER,
    EXCHANGE,
    ADJUSTMENT,
    CORRECTION,
    THEFT
}
