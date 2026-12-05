package ar.utn.tup.goblinmaster.feats.service;

import ar.utn.tup.goblinmaster.feats.dto.FeatTextDto;
import ar.utn.tup.goblinmaster.feats.dto.FeatsRequest;
import ar.utn.tup.goblinmaster.feats.dto.FeatsResponse;
import ar.utn.tup.goblinmaster.feats.entity.Feats.Tipo;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.core.Authentication;

import java.util.List;
import java.util.Map;

public interface FeatsService {
    FeatsResponse createFeat(FeatsRequest request, Authentication auth);
    FeatsResponse getFeatById(Long id, Authentication auth);

    /** Traducciones guardadas, por idioma, para el formulario de edición (dueño o ADMIN). */
    Map<String, FeatTextDto> translations(Long id, Authentication auth);
    FeatsResponse updateFeat(Long id, FeatsRequest request, Authentication auth);
    void deleteFeat(Long id, Authentication auth);
    Page<FeatsResponse> getFeats(Pageable pageable, List<Tipo> tipos, String q);

    // Homebrew
    List<FeatsResponse> mine(Authentication auth);
    void enableInCampaign(Long featId, Long campaignId, Authentication auth);
    List<FeatsResponse> listCampaignHomebrew(Long campaignId, Authentication auth);
    void disableInCampaign(Long campaignId, Long featId, Authentication auth);
}
