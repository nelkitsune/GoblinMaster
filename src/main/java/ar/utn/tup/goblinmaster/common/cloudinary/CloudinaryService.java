package ar.utn.tup.goblinmaster.common.cloudinary;

import ar.utn.tup.goblinmaster.common.i18n.Messages;
import com.cloudinary.Cloudinary;
import com.cloudinary.utils.ObjectUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.List;
import java.util.Map;

/** Subida y borrado de imágenes (avatares y portadas de campaña) en Cloudinary. */
@Service
public class CloudinaryService {

    private static final Logger log = LoggerFactory.getLogger(CloudinaryService.class);

    private static final long MAX_BYTES = 5L * 1024 * 1024; // 5 MB
    private static final List<String> ALLOWED = List.of(
            MediaType.IMAGE_JPEG_VALUE,
            MediaType.IMAGE_PNG_VALUE,
            "image/webp"
    );

    private final Cloudinary cloudinary;

    public CloudinaryService(Cloudinary cloudinary) {
        this.cloudinary = cloudinary;
    }

    public ImageUploadResult uploadImage(MultipartFile file, String folder) {
        validate(file);
        try {
            Map<?, ?> result = cloudinary.uploader().upload(file.getBytes(), ObjectUtils.asMap(
                    "folder", folder,
                    "overwrite", true
            ));
            Object bytes = result.get("bytes");
            return new ImageUploadResult(
                    (String) result.get("secure_url"),
                    (String) result.get("public_id"),
                    (Integer) result.get("width"),
                    (Integer) result.get("height"),
                    (String) result.get("format"),
                    bytes instanceof Number n ? n.longValue() : null
            );
        } catch (IOException e) {
            throw new IllegalStateException(Messages.t("error.image.upload"), e);
        }
    }

    /**
     * Borra una imagen previa. Un fallo aquí no debe romper la operación principal
     * (la nueva imagen ya quedó guardada), así que solo se registra.
     */
    public void deleteImageQuietly(String publicId) {
        if (publicId == null || publicId.isBlank()) return;
        try {
            cloudinary.uploader().destroy(publicId, ObjectUtils.emptyMap());
        } catch (Exception e) {
            log.warn("No se pudo borrar la imagen {} de Cloudinary: {}", publicId, e.getMessage());
        }
    }

    private void validate(MultipartFile file) {
        if (file == null || file.isEmpty())
            throw new IllegalArgumentException(Messages.t("error.image.empty"));
        if (file.getSize() > MAX_BYTES)
            throw new IllegalArgumentException(Messages.t("error.image.tooLarge"));
        String ct = file.getContentType();
        if (ct == null || !ALLOWED.contains(ct))
            throw new IllegalArgumentException(Messages.t("error.image.format"));
    }
}
