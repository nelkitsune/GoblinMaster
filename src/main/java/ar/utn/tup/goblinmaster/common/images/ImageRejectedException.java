package ar.utn.tup.goblinmaster.common.images;

/** El servicio de imágenes rechazó el archivo. {@code code} es el código de error del servicio. */
public class ImageRejectedException extends RuntimeException {

    private final String code;

    public ImageRejectedException(String code) {
        super("El servicio de imágenes rechazó el archivo: " + code);
        this.code = code;
    }

    public String getCode() {
        return code;
    }
}
