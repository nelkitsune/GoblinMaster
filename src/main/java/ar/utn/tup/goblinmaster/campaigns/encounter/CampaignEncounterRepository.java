package ar.utn.tup.goblinmaster.campaigns.encounter;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface CampaignEncounterRepository extends JpaRepository<CampaignEncounter, Long> {
    @EntityGraph(attributePaths = "combatants")
    Optional<CampaignEncounter> findByCampaignId(Long campaignId);

    /**
     * El combate bloqueado para escribir (SELECT … FOR UPDATE): dos guardados al mismo tiempo se
     * ordenan y el segundo ve la versión nueva, así que responde 409 en lugar de pisar al primero.
     * Si todavía no hay combate, el índice único por campaña frena al segundo alta (también 409).
     */
    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @org.springframework.data.jpa.repository.Query("select e from CampaignEncounter e where e.campaignId = :campaignId")
    Optional<CampaignEncounter> findForUpdate(@org.springframework.data.repository.query.Param("campaignId") Long campaignId);

    /** Ronda del combate guardado de la campaña (sin cargar los combatientes). */
    @org.springframework.data.jpa.repository.Query("select e.roundNumber from CampaignEncounter e where e.campaignId = :campaignId")
    Optional<Integer> findRoundByCampaignId(@org.springframework.data.repository.query.Param("campaignId") Long campaignId);
}
