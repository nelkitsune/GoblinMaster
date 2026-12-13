package ar.utn.tup.goblinmaster.common.images;

import ar.utn.tup.goblinmaster.common.exception.BadRequestException;
import ar.utn.tup.goblinmaster.common.i18n.Messages;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;

/**
 * Primera barrera, en Spring y sin red: archivo vacío, más de 5 MB o una firma binaria que no es
 * JPEG, PNG ni WebP. Ahorra mandar al servicio lo que seguro va a rechazar. La validación
 * definitiva (formato real, dimensiones, animación) la hace el servicio de imágenes.
 */
public final class ImageFileValidator {

    public static final long MAX_BYTES = 5L * 1024 * 1024;

    private ImageFileValidator() {}

    /** Valida y devuelve el contenido. El Content-Type que declara el cliente no se usa. */
    public static byte[] read(MultipartFile file) {
        if (file == null || file.isEmpty()) throw new BadRequestException(Messages.t("error.image.empty"));
        if (file.getSize() > MAX_BYTES) throw new BadRequestException(Messages.t("error.image.tooLarge"));
        byte[] data;
        try {
            data = file.getBytes();
        } catch (IOException e) {
            throw new BadRequestException(Messages.t("error.image.empty"));
        }
        if (data.length == 0) throw new BadRequestException(Messages.t("error.image.empty"));
        if (data.length > MAX_BYTES) throw new BadRequestException(Messages.t("error.image.tooLarge"));
        if (!hasImageSignature(data)) throw new BadRequestException(Messages.t("error.image.format"));
        return data;
    }

    /** true si los primeros bytes son los de un JPEG, un PNG o un WebP. */
    public static boolean hasImageSignature(byte[] h) {
        int n = h.length;
        boolean jpeg = n >= 3 && (h[0] & 0xFF) == 0xFF && (h[1] & 0xFF) == 0xD8 && (h[2] & 0xFF) == 0xFF;
        boolean png = n >= 8 && (h[0] & 0xFF) == 0x89 && h[1] == 'P' && h[2] == 'N' && h[3] == 'G'
                && h[4] == 0x0D && h[5] == 0x0A && h[6] == 0x1A && h[7] == 0x0A;
        boolean webp = n >= 12 && h[0] == 'R' && h[1] == 'I' && h[2] == 'F' && h[3] == 'F'
                && h[8] == 'W' && h[9] == 'E' && h[10] == 'B' && h[11] == 'P';
        return jpeg || png || webp;
    }
}
