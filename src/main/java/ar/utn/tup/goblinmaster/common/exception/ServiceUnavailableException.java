package ar.utn.tup.goblinmaster.common.exception;

/** Un servicio del que depende la operación no está disponible (HTTP 503). Mensaje ya traducido. */
public class ServiceUnavailableException extends RuntimeException {
    public ServiceUnavailableException(String message, Throwable cause) {
        super(message, cause);
    }
}
