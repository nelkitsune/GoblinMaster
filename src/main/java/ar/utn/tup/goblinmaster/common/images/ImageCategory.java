package ar.utn.tup.goblinmaster.common.images;

/**
 * Para qué es una imagen. Define la carpeta en el servicio de imágenes y si se sirve pública o
 * con URL firmada: las de personajes pueden ser de un PNJ oculto (un spoiler), así que solo las
 * ve quien recibe la URL firmada, es decir, quien puede ver el personaje.
 */
public enum ImageCategory {
    AVATAR("users", ImageVisibility.PUBLIC),
    CAMPAIGN("campaigns", ImageVisibility.PUBLIC),
    CHARACTER("characters", ImageVisibility.SIGNED);

    private final String folder;
    private final ImageVisibility visibility;

    ImageCategory(String folder, ImageVisibility visibility) {
        this.folder = folder;
        this.visibility = visibility;
    }

    /** Categoría del servicio de imágenes (primer segmento de la ruta). */
    public String folder() {
        return folder;
    }

    public ImageVisibility visibility() {
        return visibility;
    }
}
