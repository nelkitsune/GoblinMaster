package ar.utn.tup.goblinmaster.magic.repository;

import ar.utn.tup.goblinmaster.magic.entity.CampaignSpell;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface CampaignSpellRepository extends JpaRepository<CampaignSpell, Long> {

    boolean existsByCampaignIdAndSpellId(Long campaignId, Long spellId);

    @Query("select cs from CampaignSpell cs join fetch cs.spell where cs.campaign.id = :campaignId")
    List<CampaignSpell> findAllByCampaignId(@Param("campaignId") Long campaignId);

    void deleteByCampaignIdAndSpellId(Long campaignId, Long spellId);

    /** ¿El conjuro está habilitado en alguna campaña de la que participa este email? */
    @Query("""
        select count(cs) > 0 from CampaignSpell cs, CampaignMember m
        where cs.spell.id = :spellId and m.campaign = cs.campaign and m.user.email = :email
    """)
    boolean isVisibleThroughCampaign(@Param("spellId") Long spellId, @Param("email") String email);
}
