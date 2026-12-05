package ar.utn.tup.goblinmaster.magic.service;

import ar.utn.tup.goblinmaster.magic.dto.SpellListItem;
import ar.utn.tup.goblinmaster.magic.dto.SpellRequest;
import ar.utn.tup.goblinmaster.magic.dto.SpellResponse;
import ar.utn.tup.goblinmaster.magic.dto.SpellTextDto;
import org.springframework.security.core.Authentication;

import java.util.List;
import java.util.Map;

public interface SpellService {
    SpellResponse create(SpellRequest req, Authentication auth);
    SpellResponse get(Long id, Authentication auth);

    /** Traducciones guardadas, por idioma, para el formulario de edición (dueño o ADMIN). */
    Map<String, SpellTextDto> translations(Long id, Authentication auth);
    List<SpellListItem> search(String q, Boolean official, Authentication auth);
    List<SpellListItem> getBySpellClass(Long spellClassId);
    List<SpellListItem> getBySpellClassAndLevel(Long spellClassId, Integer level);
    SpellResponse update(Long id, SpellRequest req, Authentication auth);
    void delete(Long id, Authentication auth);

    // Homebrew
    List<SpellListItem> mine(Authentication auth);
    void enableInCampaign(Long spellId, Long campaignId, Authentication auth);
    List<SpellListItem> listCampaignHomebrew(Long campaignId, Authentication auth);
    void disableInCampaign(Long campaignId, Long spellId, Authentication auth);
}
