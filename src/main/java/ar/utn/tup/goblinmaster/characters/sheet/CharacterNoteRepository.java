package ar.utn.tup.goblinmaster.characters.sheet;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface CharacterNoteRepository extends JpaRepository<CharacterNote, Long> {
    List<CharacterNote> findByCampaignIdAndCharacterIdOrderByCreatedAtDescIdDesc(Long campaignId, Long characterId);

    long countByCampaignIdAndCharacterId(Long campaignId, Long characterId);
}
