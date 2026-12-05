package ar.utn.tup.goblinmaster.feats.repository;

import ar.utn.tup.goblinmaster.feats.entity.CampaignFeat;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface CampaignFeatRepository extends JpaRepository<CampaignFeat, Long> {

    boolean existsByCampaignIdAndFeatId(Long campaignId, Long featId);

    @Query("select cf from CampaignFeat cf join fetch cf.feat f left join fetch f.owner where cf.campaign.id = :campaignId")
    List<CampaignFeat> findAllByCampaignId(@Param("campaignId") Long campaignId);

    void deleteByCampaignIdAndFeatId(Long campaignId, Long featId);

    /** ¿La dote está habilitada en alguna campaña de la que participa este email? */
    @Query("""
        select count(cf) > 0 from CampaignFeat cf, CampaignMember m
        where cf.feat.id = :featId and m.campaign = cf.campaign and m.user.email = :email
    """)
    boolean isVisibleThroughCampaign(@Param("featId") Long featId, @Param("email") String email);
}
