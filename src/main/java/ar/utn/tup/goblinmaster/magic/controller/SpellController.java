package ar.utn.tup.goblinmaster.magic.controller;

import ar.utn.tup.goblinmaster.magic.dto.SpellListItem;
import ar.utn.tup.goblinmaster.magic.dto.SpellRequest;
import ar.utn.tup.goblinmaster.magic.dto.SpellResponse;
import ar.utn.tup.goblinmaster.magic.dto.SpellSearchResult;
import ar.utn.tup.goblinmaster.magic.dto.SpellTextDto;
import ar.utn.tup.goblinmaster.magic.service.SpellService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/magic/spells")
public class SpellController {

    private final SpellService service;

    public SpellController(SpellService service) {
        this.service = service;
    }

    /**
     * Búsqueda por nombre. official=true limita a conjuros oficiales. Con limit (1 a 200) devuelve
     * como máximo esa cantidad, primero los nombres que empiezan con q. La cabecera X-Total-Count
     * trae siempre el total de coincidencias.
     */
    @GetMapping
    public ResponseEntity<List<SpellListItem>> search(@RequestParam(value = "q", required = false) String q,
                                                      @RequestParam(value = "official", required = false) Boolean official,
                                                      @RequestParam(value = "limit", required = false) Integer limit,
                                                      Authentication auth) {
        SpellSearchResult result = service.search(q, official, limit, auth);
        return ResponseEntity.ok()
                .header("X-Total-Count", String.valueOf(result.total()))
                .body(result.items());
    }

    @GetMapping("/{id}")
    public SpellResponse get(@PathVariable Long id, Authentication auth) {
        return service.get(id, auth);
    }

    /** Textos guardados por idioma, para editar el conjuro (dueño o ADMIN). */
    @GetMapping("/{id}/translations")
    public Map<String, SpellTextDto> translations(@PathVariable Long id, Authentication auth) {
        return service.translations(id, auth);
    }

    @GetMapping("/by-class/{spellClassId}")
    public List<SpellListItem> getBySpellClass(@PathVariable Long spellClassId) {
        return service.getBySpellClass(spellClassId);
    }

    @GetMapping("/by-class/{spellClassId}/level/{level}")
    public List<SpellListItem> getBySpellClassAndLevel(@PathVariable Long spellClassId, @PathVariable Integer level) {
        return service.getBySpellClassAndLevel(spellClassId, level);
    }

    /** Conjuros caseros del usuario. */
    @GetMapping("/mine")
    public List<SpellListItem> mine(Authentication auth) {
        return service.mine(auth);
    }

    /** Un ADMIN crea conjuros oficiales; el resto de los usuarios, caseros. */
    @PostMapping
    public ResponseEntity<SpellResponse> create(@Valid @RequestBody SpellRequest req, Authentication auth) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.create(req, auth));
    }

    @PutMapping("/{id}")
    public SpellResponse update(@PathVariable Long id, @Valid @RequestBody SpellRequest req, Authentication auth) {
        return service.update(id, req, auth);
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable Long id, Authentication auth) {
        service.delete(id, auth);
        return ResponseEntity.noContent().build();
    }

    // ---- Homebrew en campañas (equivalente a /api/campaigns/{id}/homebrew/spells) ----

    @PostMapping("/{id}/campaigns/{campaignId}")
    public ResponseEntity<Void> enableInCampaign(@PathVariable Long id, @PathVariable Long campaignId,
                                                 Authentication auth) {
        service.enableInCampaign(id, campaignId, auth);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/campaigns/{campaignId}/homebrew")
    public List<SpellListItem> listCampaignHomebrew(@PathVariable Long campaignId, Authentication auth) {
        return service.listCampaignHomebrew(campaignId, auth);
    }

    @DeleteMapping("/campaigns/{campaignId}/{spellId}")
    public ResponseEntity<Void> disableInCampaign(@PathVariable Long campaignId, @PathVariable Long spellId,
                                                  Authentication auth) {
        service.disableInCampaign(campaignId, spellId, auth);
        return ResponseEntity.noContent().build();
    }
}
