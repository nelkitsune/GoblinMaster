package ar.utn.tup.goblinmaster.common.images;

import jakarta.persistence.*;
import lombok.Getter;

import java.time.Instant;
import java.util.UUID;

/**
 * Referencia a una imagen guardada en el servicio de imágenes. El archivo no está en la base:
 * solo el UUID con el que lo guarda el servicio y sus metadatos. Las filas no se borran; pasan a
 * DELETED. Los cambios de estado van por los métodos de abajo, que respetan los CHECK de V60.
 */
@Entity
@Table(name = "images")
@Getter
public class Image {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 36, updatable = false, columnDefinition = "CHAR(36)")
    private String uuid;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16, updatable = false)
    private ImageCategory category;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 8, updatable = false)
    private ImageVisibility visibility;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private ImageStatus status;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 24, updatable = false)
    private ImageSource source;

    /** Quien la subió. La FK existe en la base; acá alcanza con el id. */
    @Column(name = "owner_user_id")
    private Long ownerUserId;

    /** Dimensiones de lo que guarda el servicio (la variante large), no las del original. */
    private Integer width;
    private Integer height;

    @Column(name = "original_bytes")
    private Long originalBytes;

    @Column(name = "stored_bytes")
    private Long storedBytes;

    @Column(name = "delete_attempts", nullable = false)
    private int deleteAttempts;

    @Column(name = "created_at", insertable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", insertable = false, updatable = false)
    private Instant updatedAt;

    @Column(name = "deleted_at")
    private Instant deletedAt;

    protected Image() {
    }

    public static Image pending(ImageCategory category, Long ownerUserId, ImageSource source) {
        Image i = new Image();
        i.uuid = UUID.randomUUID().toString();
        i.category = category;
        i.visibility = category.visibility();
        i.status = ImageStatus.PENDING;
        i.source = source;
        i.ownerUserId = ownerUserId;
        return i;
    }

    /** Guarda lo que informó el servicio al terminar la subida. Sigue PENDING hasta asignarse. */
    public void stored(ImageServiceClient.StoredImage stored) {
        requireStatus(ImageStatus.PENDING);
        this.width = stored.width();
        this.height = stored.height();
        this.originalBytes = stored.originalBytes();
        this.storedBytes = stored.storedBytes();
    }

    /** Asignada a una entidad. */
    public void activate() {
        requireStatus(ImageStatus.PENDING);
        if (width == null) throw new IllegalStateException("La imagen no terminó de subirse");
        this.status = ImageStatus.ACTIVE;
    }

    /** Reemplazada o dada de baja: hay que borrarla del servicio. */
    public void markDeletePending() {
        if (status == ImageStatus.DELETED) return;
        this.status = ImageStatus.DELETE_PENDING;
    }

    public void markDeleted() {
        this.status = ImageStatus.DELETED;
        this.deletedAt = Instant.now();
    }

    public void deleteFailed() {
        this.deleteAttempts++;
    }

    public boolean isActive() {
        return status == ImageStatus.ACTIVE;
    }

    private void requireStatus(ImageStatus expected) {
        if (status != expected) {
            throw new IllegalStateException("Imagen " + uuid + " en estado " + status + ", se esperaba " + expected);
        }
    }
}
