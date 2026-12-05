package ar.utn.tup.goblinmaster.feats.controller;

import ar.utn.tup.goblinmaster.common.exception.BadRequestException;
import ar.utn.tup.goblinmaster.common.i18n.Messages;
import ar.utn.tup.goblinmaster.feats.dto.FeatTextDto;
import ar.utn.tup.goblinmaster.feats.dto.FeatsRequest;
import ar.utn.tup.goblinmaster.feats.dto.FeatsResponse;
import ar.utn.tup.goblinmaster.feats.entity.Feats;
import ar.utn.tup.goblinmaster.feats.service.FeatsService;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

@RestController
@RequestMapping("/api/feats")
public class FeatsController {

    private static final int MAX_PAGE_SIZE = 50;

    private final FeatsService service;

    public FeatsController(FeatsService service) {
        this.service = service;
    }

    /**
     * Dotes oficiales paginadas. Filtros opcionales: tipo (uno) o tipos (lista separada por comas).
     */
    @GetMapping
    public Page<FeatsResponse> getFeats(
            @PageableDefault(size = 12) Pageable pageable,
            @RequestParam(value = "tipo", required = false) String tipo,
            @RequestParam(value = "tipos", required = false) String tiposCsv,
            @RequestParam(value = "q", required = false) String q) {
        if (pageable.getPageSize() > MAX_PAGE_SIZE) {
            throw new BadRequestException(Messages.t("error.pageSize.max", MAX_PAGE_SIZE));
        }
        return service.getFeats(pageable, parseTipos(tipo, tiposCsv), q);
    }

    @GetMapping("/{id}")
    public FeatsResponse getFeatById(@PathVariable Long id, Authentication auth) {
        return service.getFeatById(id, auth);
    }

    /** Textos guardados por idioma, para editar la dote (dueño o ADMIN). */
    @GetMapping("/{id}/translations")
    public Map<String, FeatTextDto> translations(@PathVariable Long id, Authentication auth) {
        return service.translations(id, auth);
    }

    /** Dotes caseras del usuario. */
    @GetMapping("/mine")
    public List<FeatsResponse> mine(Authentication auth) {
        return service.mine(auth);
    }

    /** Crea una dote casera, u oficial si official=true y el usuario es ADMIN. */
    @PostMapping
    public ResponseEntity<FeatsResponse> createFeat(@Valid @RequestBody FeatsRequest request, Authentication auth) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.createFeat(request, auth));
    }

    @PutMapping("/{id}")
    public FeatsResponse updateFeat(@PathVariable Long id, @Valid @RequestBody FeatsRequest request,
                                    Authentication auth) {
        return service.updateFeat(id, request, auth);
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> deleteFeat(@PathVariable Long id, Authentication auth) {
        service.deleteFeat(id, auth);
        return ResponseEntity.noContent().build();
    }

    // ---- Homebrew en campañas (equivalente a /api/campaigns/{id}/homebrew/feats) ----

    @PostMapping("/{id}/campaigns/{campaignId}")
    public ResponseEntity<Void> enableInCampaign(@PathVariable Long id, @PathVariable Long campaignId,
                                                 Authentication auth) {
        service.enableInCampaign(id, campaignId, auth);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/campaigns/{campaignId}/homebrew")
    public List<FeatsResponse> listCampaignHomebrew(@PathVariable Long campaignId, Authentication auth) {
        return service.listCampaignHomebrew(campaignId, auth);
    }

    @DeleteMapping("/campaigns/{campaignId}/{featId}")
    public ResponseEntity<Void> disableInCampaign(@PathVariable Long campaignId, @PathVariable Long featId,
                                                  Authentication auth) {
        service.disableInCampaign(campaignId, featId, auth);
        return ResponseEntity.noContent().build();
    }

    private static List<Feats.Tipo> parseTipos(String tipo, String tiposCsv) {
        List<Feats.Tipo> tipos = new ArrayList<>();
        try {
            if (tiposCsv != null && !tiposCsv.isBlank()) {
                for (String t : tiposCsv.split(",")) {
                    if (!t.isBlank()) tipos.add(Feats.Tipo.valueOf(t.trim().toUpperCase(Locale.ROOT)));
                }
            }
            if (tipo != null && !tipo.isBlank()) {
                tipos.add(Feats.Tipo.valueOf(tipo.trim().toUpperCase(Locale.ROOT)));
            }
        } catch (IllegalArgumentException ex) {
            throw new BadRequestException(Messages.t("error.feat.invalidType"));
        }
        return tipos;
    }
}
