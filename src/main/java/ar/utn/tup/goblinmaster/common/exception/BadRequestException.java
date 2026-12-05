package ar.utn.tup.goblinmaster.common.exception;

/**
 * Error de negocio por datos inválidos (HTTP 400). Su mensaje ya está traducido y se muestra
 * tal cual. Las IllegalArgumentException de otras librerías, en cambio, responden un mensaje
 * genérico para no filtrar detalles internos.
 */
public class BadRequestException extends IllegalArgumentException {
    public BadRequestException(String message) {
        super(message);
    }
}
