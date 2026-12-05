package ar.utn.tup.goblinmaster.common.exception;

/** El usuario está autenticado pero no tiene permiso para la operación (HTTP 403). */
public class ForbiddenException extends RuntimeException {
    public ForbiddenException(String message) {
        super(message);
    }
}
