package ar.utn.tup.goblinmaster.characters.sheet;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface CharacterAttributeRepository extends JpaRepository<CharacterAttribute, Long> {

    /** Los del personaje (sin campaña) y los de esta campaña. Filtra los secretos quien llama. */
    @Query("""
        select a from CharacterAttribute a
        where a.characterId = :characterId and (a.campaignId is null or a.campaignId = :campaignId)
        order by a.displayOrder, a.id
    """)
    List<CharacterAttribute> findForCampaign(@Param("characterId") Long characterId, @Param("campaignId") Long campaignId);

    long countByCharacterId(Long characterId);
}
