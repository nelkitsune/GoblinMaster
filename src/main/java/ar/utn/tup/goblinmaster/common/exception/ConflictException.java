package ar.utn.tup.goblinmaster.common.exception;

/** La operación choca con el estado actual de los datos (HTTP 409). */
public class ConflictException extends RuntimeException {
    public ConflictException(String message) {
        super(message);
    }
}
