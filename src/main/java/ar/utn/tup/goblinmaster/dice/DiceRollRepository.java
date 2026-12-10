package ar.utn.tup.goblinmaster.dice;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface DiceRollRepository extends JpaRepository<DiceRoll, Long> {

    /**
     * Ids del historial de una campaña, del más nuevo al más viejo. {@code visibilities} lo arma
     * el servicio según el rol: a un jugador solo se le pasa PUBLIC, así las secretas ni se leen.
     */
    @Query("""
        select r.id from DiceRoll r
        where r.campaignId = :campaignId and r.visibility in :visibilities
          and (:authorId is null or r.createdBy.id = :authorId)
          and (:before is null or r.id < :before)
        order by r.id desc
    """)
    List<Long> findCampaignPage(@Param("campaignId") Long campaignId,
                                @Param("visibilities") Collection<RollVisibility> visibilities,
                                @Param("authorId") Long authorId,
                                @Param("before") Long before,
                                Pageable page);

    /** Ids del historial general (sin campaña) de un usuario. */
    @Query("""
        select r.id from DiceRoll r
        where r.campaignId is null and r.createdBy.id = :userId and (:before is null or r.id < :before)
        order by r.id desc
    """)
    List<Long> findPersonalPage(@Param("userId") Long userId, @Param("before") Long before, Pageable page);

    /** Las tiradas con sus resultados y su autor, en una sola consulta. */
    @EntityGraph(attributePaths = {"results", "createdBy"})
    @Query("select r from DiceRoll r where r.id in :ids")
    List<DiceRoll> findWithResults(@Param("ids") Collection<Long> ids);

    @EntityGraph(attributePaths = {"results", "createdBy"})
    @Query("select r from DiceRoll r where r.id = :id and r.campaignId = :campaignId and r.visibility in :visibilities")
    Optional<DiceRoll> findInCampaign(@Param("id") Long id, @Param("campaignId") Long campaignId,
                                      @Param("visibilities") Collection<RollVisibility> visibilities);

    @Modifying
    @Query("delete from DiceRoll r where r.campaignId is null and r.createdBy.id = :userId")
    int deletePersonal(@Param("userId") Long userId);
}
