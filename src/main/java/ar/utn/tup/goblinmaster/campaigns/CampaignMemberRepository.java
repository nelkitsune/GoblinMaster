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

