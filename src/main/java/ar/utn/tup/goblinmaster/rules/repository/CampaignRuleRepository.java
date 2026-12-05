package ar.utn.tup.goblinmaster.rules.repository;

import ar.utn.tup.goblinmaster.rules.entity.CampaignRule;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface CampaignRuleRepository extends JpaRepository<CampaignRule, Long> {

    boolean existsByCampaignIdAndRuleId(Long campaignId, Long ruleId);

    @Query("select cr from CampaignRule cr join fetch cr.rule r left join fetch r.owner where cr.campaign.id = :campaignId")
    List<CampaignRule> findAllByCampaignId(@Param("campaignId") Long campaignId);

    void deleteByCampaignIdAndRuleId(Long campaignId, Long ruleId);

    /** ¿La regla está habilitada en alguna campaña de la que participa este email? */
    @Query("""
        select count(cr) > 0 from CampaignRule cr, CampaignMember m
        where cr.rule.id = :ruleId and m.campaign = cr.campaign and m.user.email = :email
    """)
    boolean isVisibleThroughCampaign(@Param("ruleId") Long ruleId, @Param("email") String email);
}
