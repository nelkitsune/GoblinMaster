package ar.utn.tup.goblinmaster.campaigns;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface CampaignCharacterRepository extends JpaRepository<CampaignCharacter, Long> {

    @Query("""
        select cc from CampaignCharacter cc
        join fetch cc.character
        where cc.campaign.id = :campaignId
    """)
    List<CampaignCharacter> findAllByCampaignId(@Param("campaignId") Long campaignId);

    Optional<CampaignCharacter> findByCampaignIdAndCharacterId(Long campaignId, Long characterId);

    /** ¿El personaje participa (vínculo activo) de alguna campaña cuyo dueño es este email? */
    @Query("""
        select count(cc) > 0 from CampaignCharacter cc, CampaignMember m
        where cc.character.id = :characterId
          and cc.deletedAt is null
          and m.campaign = cc.campaign
          and m.user.email = :email
          and m.role = ar.utn.tup.goblinmaster.campaigns.CampaignMember.CampaignRole.OWNER
    """)
    boolean existsActiveInCampaignOwnedBy(@Param("characterId") Long characterId, @Param("email") String email);
}
