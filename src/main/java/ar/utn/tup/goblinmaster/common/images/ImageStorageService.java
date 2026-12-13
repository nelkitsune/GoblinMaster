package ar.utn.tup.goblinmaster.common.images;

import ar.utn.tup.goblinmaster.common.exception.BadRequestException;
import ar.utn.tup.goblinmaster.common.exception.ServiceUnavailableException;
import ar.utn.tup.goblinmaster.common.i18n.Messages;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.multipart.MultipartFile;

import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.function.Function;

/**
 * Casos de uso de las imágenes propias. Ordena la subida para que nunca quede una entidad
 * apuntando a un archivo que no existe, y para que todo archivo sin dueño quede registrado y se
 * limpie:
 *
 * <ol>
 *   <li>validación rápida en Spring;</li>
 *   <li>fila PENDING (transacción corta, sin la red adentro);</li>
 *   <li>subida al servicio con el UUID de la fila (idempotente: se puede reintentar);</li>
 *   <li>transacción del dominio: permisos, la entidad apunta a la nueva (ACTIVE) y la anterior
 *       pasa a DELETE_PENDING;</li>
 *   <li>después del commit, borrado de la anterior en el servicio. Si falla, lo reintenta el
 *       barrido ({@link #sweep()}).</li>
 * </ol>
 *
 * Si el paso 4 falla (perdió el permiso, la campaña se archivó), la nueva se descarta.
 */
@Service
public class ImageStorageService {

    private static final Logger log = LoggerFactory.getLogger(ImageStorageService.class);
    private static final int SWEEP_BATCH = 100;
    private static final int ORPHAN_BATCH = 500;

    private final ImageRepository images;
    private final ImageServiceClient client;
    private final ImageUrls urls;
    private final ImagesProperties props;
    private final TransactionTemplate tx;

    public ImageStorageService(ImageRepository images, ImageServiceClient client, ImageUrls urls,
                               ImagesProperties props, PlatformTransactionManager txManager) {
        this.images = images;
        this.client = client;
        this.urls = urls;
        this.props = props;
        // Siempre una transacción propia: estos métodos también corren después del commit de otra
        // (borrado diferido), y ahí una transacción REQUIRED se sumaría a la que ya terminó y sus
        // cambios se perderían.
        this.tx = new TransactionTemplate(txManager);
        this.tx.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    /**
     * Sube una imagen y se la asigna a una entidad. {@code assign} corre dentro de una
     * transacción con la imagen ya guardada: verifica los permisos, apunta la entidad a la imagen
     * y devuelve la imagen que tenía antes (o null). Devuelve la URL para la respuesta.
     */
    public String replace(MultipartFile file, ImageCategory category, Long ownerUserId, Function<Image, Image> assign) {
        byte[] data = ImageFileValidator.read(file);

        Image pending = tx.execute(s -> images.save(Image.pending(category, ownerUserId, ImageSource.UPLOAD)));
        ImageServiceClient.StoredImage stored;
        try {
            stored = client.put(category, pending.getUuid(), data);
        } catch (ImageRejectedException e) {
            markDeleted(pending.getId());
            throw new BadRequestException(Messages.t(messageKey(e.getCode())));
        } catch (ImageServiceUnavailableException e) {
            // Puede haber quedado guardada a medias: la fila sigue PENDING y la limpia el barrido.
            log.warn("Servicio de imágenes no disponible al subir {}: {}", pending.getUuid(), e.getMessage());
            throw new ServiceUnavailableException(Messages.t("error.image.unavailable"), e);
        }

        Image[] result;
        try {
            result = tx.execute(s -> {
                Image image = images.findById(pending.getId()).orElseThrow();
                image.stored(stored);
                image.activate();
                Image previous = assign.apply(image);
                if (previous != null && !previous.getId().equals(image.getId())) previous.markDeletePending();
                return new Image[]{image, previous};
            });
        } catch (RuntimeException e) {
            discard(pending);
            throw e;
        }

        Image previous = result[1];
        if (previous != null && !previous.getId().equals(result[0].getId())) deleteFromService(previous.getId());
        log.info("Imagen {} guardada ({} {}x{}, {} → {} bytes)", result[0].getUuid(), category,
                stored.width(), stored.height(), stored.originalBytes(), stored.storedBytes());
        return urls.url(result[0]);
    }

    /**
     * Para usar dentro de una transacción que acaba de desvincular la imagen de su entidad: la
     * marca para borrar y la borra del servicio después del commit (si la transacción se
     * deshace, no se borra nada).
     */
    public void release(Image image) {
        if (image == null) return;
        image.markDeletePending();
        Long id = image.getId();
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    deleteFromService(id);
                }
            });
        } else {
            images.save(image);
            deleteFromService(id);
        }
    }

    // ------------------------------------------------------------------ barrido

    public record SweepResult(int deleted, int abandoned, int orphans, int failures) {}

    /**
     * Reintenta los borrados pendientes, descarta las subidas que quedaron a medias y, si está
     * habilitado, borra del servicio los archivos que la base no conoce. Lo llama
     * {@link ImageCleanupJob}; es seguro correrlo en cualquier momento.
     */
    public SweepResult sweep() {
        Instant now = Instant.now();
        Instant graceLimit = now.minus(props.pendingGrace());
        int deleted = 0, abandoned = 0, orphans = 0, failures = 0;

        for (Image i : images.findStale(ImageStatus.DELETE_PENDING, now, PageRequest.of(0, SWEEP_BATCH))) {
            if (deleteFromService(i.getId())) deleted++; else failures++;
        }
        for (Image i : images.findStale(ImageStatus.PENDING, graceLimit, PageRequest.of(0, SWEEP_BATCH))) {
            if (deleteFromService(i.getId())) abandoned++; else failures++;
        }
        if (props.orphanSweepEnabled()) {
            for (ImageCategory category : ImageCategory.values()) {
                try {
                    List<String> candidates = client.listOlderThan(category, graceLimit, ORPHAN_BATCH);
                    if (candidates.isEmpty()) continue;
                    var live = new HashSet<>(images.findLiveUuids(candidates));
                    for (String uuid : candidates) {
                        if (live.contains(uuid)) continue;
                        client.delete(category, uuid);
                        orphans++;
                        log.info("Imagen huérfana {} borrada del servicio ({})", uuid, category);
                    }
                } catch (RuntimeException e) {
                    failures++;
                    log.warn("Barrido de huérfanas de {} interrumpido: {}", category, e.getMessage());
                }
            }
        }
        if (deleted + abandoned + orphans + failures > 0) {
            log.info("Barrido de imágenes: {} borradas, {} subidas abandonadas, {} huérfanas, {} fallas",
                    deleted, abandoned, orphans, failures);
        }
        return new SweepResult(deleted, abandoned, orphans, failures);
    }

    // ------------------------------------------------------------------ helpers

    /** Borra el archivo y marca la fila DELETED. false si el servicio no respondió (queda para el barrido). */
    boolean deleteFromService(Long imageId) {
        record Ref(ImageCategory category, String uuid, ImageStatus status) {}
        Ref image = tx.execute(s -> images.findById(imageId)
                .map(i -> new Ref(i.getCategory(), i.getUuid(), i.getStatus())).orElse(null));
        if (image == null || image.status() == ImageStatus.DELETED) return true;
        if (image.status() == ImageStatus.ACTIVE) {
            // Nunca se borra una imagen en uso.
            log.error("Se pidió borrar la imagen activa {}: se ignora", image.uuid());
            return false;
        }
        try {
            client.delete(image.category(), image.uuid());
        } catch (RuntimeException e) {
            log.warn("No se pudo borrar la imagen {} del servicio: {}", image.uuid(), e.getMessage());
            tx.executeWithoutResult(s -> images.findById(imageId).ifPresent(Image::deleteFailed));
            return false;
        }
        markDeleted(imageId);
        return true;
    }

    private void markDeleted(Long imageId) {
        tx.executeWithoutResult(s -> images.findById(imageId).ifPresent(i -> {
            if (i.getStatus() != ImageStatus.ACTIVE) i.markDeleted();
        }));
    }

    /** La subida no llegó a asignarse: se borra del servicio, o queda PENDING para el barrido. */
    private void discard(Image pending) {
        try {
            client.delete(pending.getCategory(), pending.getUuid());
            markDeleted(pending.getId());
        } catch (RuntimeException e) {
            log.warn("No se pudo descartar la imagen {}: queda para el barrido ({})", pending.getUuid(), e.getMessage());
        }
    }

    static String messageKey(String serviceCode) {
        return switch (serviceCode) {
            case "file_empty" -> "error.image.empty";
            case "file_too_large" -> "error.image.tooLarge";
            case "invalid_dimensions" -> "error.image.dimensions";
            case "corrupt_image" -> "error.image.corrupt";
            default -> "error.image.format";
        };
    }
}
