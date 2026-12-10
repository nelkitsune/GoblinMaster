package ar.utn.tup.goblinmaster.campaigns;

import ar.utn.tup.goblinmaster.campaigns.CampaignMember.CampaignRole;
import ar.utn.tup.goblinmaster.users.User;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface CampaignMemberRepository extends JpaRepository<CampaignMember, Long> {
    Optional<CampaignMember> findByCampaignIdAndUserEmail(Long campaignId, String email);
    boolean existsByCampaignIdAndUserId(Long campaignId, Long userId);
    boolean existsByCampaignIdAndUserEmailAndRole(Long campaignId, String email, CampaignRole role);

    List<CampaignMember> findAllByCampaignId(Long campaignId);
    long countByCampaignIdAndRole(Long campaignId, CampaignRole role);
    void deleteByCampaignIdAndUserId(Long campaignId, Long userId);
    long countByCampaignId(Long campaignId);

    /**
     * Marca la campaña como abierta por el usuario. UPDATE directo: no pasa por la entidad
     * Campaign, así que no cambia campaigns.updated_at. Devuelve 0 si no es miembro.
     */
    @org.springframework.data.jpa.repository.Modifying(clearAutomatically = true, flushAutomatically = true)
    @org.springframework.data.jpa.repository.Query("""
            update CampaignMember m set m.lastOpenedAt = :now
            where m.campaign.id = :campaignId and m.user.id = :userId
            """)
    int touchLastOpened(@org.springframework.data.repository.query.Param("campaignId") Long campaignId,
                        @org.springframework.data.repository.query.Param("userId") Long userId,
                        @org.springframework.data.repository.query.Param("now") java.time.Instant now);

    /** true si {@code playerId} participa de alguna campaña que dirige {@code ownerId}. */
    @org.springframework.data.jpa.repository.Query("""
            select count(m) > 0 from CampaignMember m
            where m.user.id = :playerId and m.campaign.id in (
                select o.campaign.id from CampaignMember o where o.user.id = :ownerId and o.role = :ownerRole)
            """)
    boolean existsPlayerInCampaignsOf(@org.springframework.data.repository.query.Param("ownerId") Long ownerId,
                                      @org.springframework.data.repository.query.Param("playerId") Long playerId,
                                      @org.springframework.data.repository.query.Param("ownerRole") CampaignRole ownerRole);
}

