package ar.utn.tup.goblinmaster.common.images;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

/**
 * Operaciones contra el servicio de imágenes. Abstrae el transporte: la lógica de usuarios,
 * campañas y personajes no sabe que del otro lado hay un servicio Node.
 *
 * Errores: {@link ImageRejectedException} si el servicio rechazó el archivo (no tiene sentido
 * reintentar) y {@link ImageServiceUnavailableException} si no respondió o falló (ya se
 * reintentó lo que se podía reintentar).
 */
public interface ImageServiceClient {

    /** Lo que el servicio informa de una imagen guardada. */
    record StoredImage(String id, int width, int height, long originalBytes, long storedBytes) {}

    /** Guarda el archivo con ese UUID. Idempotente: repetirlo con el mismo archivo no duplica. */
    StoredImage put(ImageCategory category, String uuid, byte[] data);

    Optional<StoredImage> get(ImageCategory category, String uuid);

    /** true si la borró; false si no existía (para el que llama, el resultado es el mismo). */
    boolean delete(ImageCategory category, String uuid);

    /** UUID de las imágenes de una categoría creadas antes de {@code olderThan}. */
    List<String> listOlderThan(ImageCategory category, Instant olderThan, int limit);
}
