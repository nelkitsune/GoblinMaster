package ar.utn.tup.goblinmaster.common.exception;

/** Recurso inexistente o no visible para el usuario actual (HTTP 404). */
public class NotFoundException extends RuntimeException {
    public NotFoundException(String message) {
        super(message);
    }
}
