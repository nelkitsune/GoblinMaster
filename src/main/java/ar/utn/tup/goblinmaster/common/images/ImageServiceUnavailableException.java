package ar.utn.tup.goblinmaster.common.images;

/** El servicio de imágenes no respondió, tardó demasiado o falló, después de los reintentos. */
public class ImageServiceUnavailableException extends RuntimeException {
    public ImageServiceUnavailableException(String message, Throwable cause) {
        super(message, cause);
    }
}
