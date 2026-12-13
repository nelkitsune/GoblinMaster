package ar.utn.tup.goblinmaster.common.images;

import org.springframework.stereotype.Component;

/**
 * URL que va en las respuestas: si la entidad tiene una imagen activa, la del servicio
 * ({@code /media/{carpeta}/{uuid}/standard}, firmada si es privada); si no, {@code null}.
 *
 * <p>La URL firmada se arma solo acá, al responder: quien recibe la respuesta ya pasó los
 * controles de permisos (un PNJ oculto no le llega al jugador, y con él tampoco su imagen).
 */
@Component
public class ImageUrls {

    static final String DEFAULT_VARIANT = "standard";

    private final ImageUrlSigner signer;
    private final String publicPath;

    public ImageUrls(ImageUrlSigner signer, ImagesProperties props) {
        this.signer = signer;
        this.publicPath = props.publicPath();
    }

    public String url(Image image) {
        if (image == null || !image.isActive()) return null;
        String path = publicPath + "/" + image.getCategory().folder() + "/" + image.getUuid() + "/" + DEFAULT_VARIANT;
        return image.getVisibility() == ImageVisibility.SIGNED
                ? path + "?" + signer.query(image.getCategory(), image.getUuid())
                : path;
    }
}
