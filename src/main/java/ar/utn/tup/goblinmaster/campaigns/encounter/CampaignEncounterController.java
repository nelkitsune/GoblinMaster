package ar.utn.tup.goblinmaster.campaigns.encounter;

import ar.utn.tup.goblinmaster.campaigns.encounter.dto.EncounterRequest;
import ar.utn.tup.goblinmaster.campaigns.encounter.dto.EncounterResponse;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

/** Último combate (gestor de iniciativa) de la campaña. Solo para el director. */
@RestController
@RequestMapping("/api/campaigns/{campaignId}/encounter")
public class CampaignEncounterController {

    private final CampaignEncounterService service;

    public CampaignEncounterController(CampaignEncounterService service) {
        this.service = service;
    }

    /** 200 con el combate guardado, o 204 si la campaña no tiene ninguno. */
    @GetMapping
    public ResponseEntity<EncounterResponse> get(@PathVariable Long campaignId, Authentication auth) {
        return service.get(campaignId, auth).map(ResponseEntity::ok).orElseGet(() -> ResponseEntity.noContent().build());
    }

    /** Guarda el combate y reemplaza al anterior. 409 si la versión no coincide con la guardada. */
    @PutMapping
    public EncounterResponse save(@PathVariable Long campaignId, @Valid @RequestBody EncounterRequest req,
                                  Authentication auth) {
        return service.save(campaignId, req, auth);
    }

    @DeleteMapping
    public ResponseEntity<Void> delete(@PathVariable Long campaignId, Authentication auth) {
        service.delete(campaignId, auth);
        return ResponseEntity.noContent().build();
    }
}
