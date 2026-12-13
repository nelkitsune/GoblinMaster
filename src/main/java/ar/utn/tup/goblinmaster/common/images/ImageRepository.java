package ar.utn.tup.goblinmaster.common.images;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface ImageRepository extends JpaRepository<Image, Long> {

    Optional<Image> findByUuid(String uuid);

    /** Para recorrer por tandas (control de imágenes después de restaurar un backup). */
    List<Image> findByStatusAndIdGreaterThanOrderById(ImageStatus status, Long afterId, Pageable page);

    /** Para el barrido: las que esperan borrarse y las subidas que quedaron a medias. */
    @Query("""
        select i from Image i
        where i.status = :status and i.updatedAt < :before
        order by i.updatedAt
        """)
    List<Image> findStale(@Param("status") ImageStatus status, @Param("before") Instant before, Pageable page);

    /** UUID que la base conoce y no están borrados (para detectar huérfanos en el servicio). */
    @Query("select i.uuid from Image i where i.uuid in :uuids and i.status <> ar.utn.tup.goblinmaster.common.images.ImageStatus.DELETED")
    List<String> findLiveUuids(@Param("uuids") Collection<String> uuids);
}
