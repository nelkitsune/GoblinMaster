package ar.utn.tup.goblinmaster.campaigns.xplog.repository;

import ar.utn.tup.goblinmaster.campaigns.xplog.entity.SessionXpLog;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/**
 * Los participantes se cargan en lote (@BatchSize en la entidad) para poder paginar
 * en la base de datos sin traer todos los registros a memoria.
 */
public interface SessionXpLogRepository extends JpaRepository<SessionXpLog, Long> {

    Page<SessionXpLog> findByCampaignIdOrderByCreatedAtDesc(Long campaignId, Pageable pageable);

    @Query(value = """
            select l from SessionXpLog l
            where l.campaignId = :campaignId
              and exists (select 1 from SessionXpLogParticipant p where p.log = l and p.userId = :userId)
            order by l.createdAt desc
            """,
            countQuery = """
            select count(l) from SessionXpLog l
            where l.campaignId = :campaignId
              and exists (select 1 from SessionXpLogParticipant p where p.log = l and p.userId = :userId)
            """)
    Page<SessionXpLog> findByCampaignIdAndParticipantUserId(@Param("campaignId") Long campaignId,
                                                            @Param("userId") Long userId,
                                                            Pageable pageable);
}
