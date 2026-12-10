package ar.utn.tup.goblinmaster.treasury;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

/**
 * Historial de la tesorería. Extiende {@link Repository} y no {@code JpaRepository} a propósito:
 * solo permite dar de alta y leer. No hay delete, ni deleteAll, ni ningún otro método que edite
 * o borre un movimiento ya registrado.
 */
public interface WalletMovementRepository extends Repository<WalletMovement, Long> {

    WalletMovement save(WalletMovement movement);

    Optional<WalletMovement> findByActorIdAndIdempotencyKey(Long actorId, String idempotencyKey);

    @EntityGraph(attributePaths = {"entries", "actor"})
    @Query("select m from WalletMovement m where m.id = :id and m.campaignId = :campaignId")
    Optional<WalletMovement> findInCampaign(@Param("id") Long id, @Param("campaignId") Long campaignId);

    boolean existsByCorrectsMovementId(Long movementId);

    @EntityGraph(attributePaths = {"entries", "actor"})
    @Query("select m from WalletMovement m where m.id in :ids")
    List<WalletMovement> findWithEntries(@Param("ids") Collection<Long> ids);

    /** Pares (movimiento corregido, corrección) de los ids dados. */
    @Query("select m.correctsMovementId, m.id from WalletMovement m where m.correctsMovementId in :ids")
    List<Object[]> findCorrections(@Param("ids") Collection<Long> ids);

    /**
     * Página de ids, del más nuevo al más viejo. Con {@code allWallets} (el director) no filtra
     * por monedero; si no, solo los movimientos con algún asiento en {@code walletIds}, y sin los
     * ocultos (robos que el jugador no notó) que el director todavía no reveló.
     */
    @Query("""
            select distinct m.id from WalletMovement m join m.entries e
            where m.campaignId = :campaignId
              and (:allWallets = true or e.walletId in :walletIds)
              and (:allWallets = true or m.concealed = false
                   or exists (select r.movementId from WalletMovementReveal r where r.movementId = m.id))
              and (:walletId is null or e.walletId = :walletId)
              and (:type is null or m.type = :type)
              and (:from is null or m.createdAt >= :from)
              and (:to is null or m.createdAt < :to)
              and (:before is null or m.id < :before)
            order by m.id desc""")
    List<Long> findPage(@Param("campaignId") Long campaignId,
                        @Param("allWallets") boolean allWallets,
                        @Param("walletIds") Collection<Long> walletIds,
                        @Param("walletId") Long walletId,
                        @Param("type") MovementType type,
                        @Param("from") Instant from,
                        @Param("to") Instant to,
                        @Param("before") Long before,
                        Pageable page);
}
