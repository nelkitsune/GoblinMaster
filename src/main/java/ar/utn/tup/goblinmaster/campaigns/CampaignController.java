package ar.utn.tup.goblinmaster.campaigns;

import ar.utn.tup.goblinmaster.campaigns.dto.*;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/campaigns")
public class CampaignController {

    private final CampaignService service;

    public CampaignController(CampaignService service) {
        this.service = service;
    }

    @PostMapping
    public ResponseEntity<CampaignResponse> create(@Valid @RequestBody CreateCampaignRequest req, Authentication auth) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.create(req, auth));
    }

    /** Campañas del usuario. status: all | active | archived. */
    @GetMapping
    public List<CampaignResponse> mine(Authentication auth,
                                       @RequestParam(defaultValue = "all") String status,
                                       @RequestParam(required = false) String name) {
        return service.listUserCampaignsFiltered(status, name, auth);
    }

    @GetMapping("/my")
    public List<CampaignResponse> listMyCampaigns(Authentication auth) {
        return service.listUserCampaignsFiltered("all", null, auth);
    }

    /** Últimas campañas que abrió el usuario. limit: 1 a 20 (4 por defecto). */
    @GetMapping("/recent")
    public List<CampaignResponse> recent(Authentication auth, @RequestParam(required = false) Integer limit) {
        return service.listRecent(limit, auth);
    }

    /** Registra que el usuario abrió la campaña (para "últimas usadas"). */
    @PostMapping("/{id}/opened")
    public ResponseEntity<Void> opened(@PathVariable Long id, Authentication auth) {
        service.markOpened(id, auth);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/{id}")
    public CampaignResponse getOne(@PathVariable Long id, Authentication auth) {
        return service.getOne(id, auth);
    }

    @PatchMapping("/{id}")
    public CampaignResponse update(@PathVariable Long id, @Valid @RequestBody UpdateCampaignRequest req,
                                   Authentication auth) {
        return service.update(id, req, auth);
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> softDelete(@PathVariable Long id, Authentication auth) {
        service.softDelete(id, auth);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/join")
    public CampaignResponse join(@Valid @RequestBody JoinByCodeRequest req, Authentication auth) {
        return service.joinByCode(req.code(), auth);
    }

    // ---- Miembros ----

    @GetMapping("/{id}/members")
    public List<MemberResponse> members(@PathVariable Long id, Authentication auth) {
        return service.listMembers(id, auth);
    }

    @PostMapping("/{id}/members")
    public ResponseEntity<Void> addMember(@PathVariable Long id, @Valid @RequestBody AddMemberRequest req,
                                          Authentication auth) {
        service.addMember(id, req, auth);
        return ResponseEntity.noContent().build();
    }

    @DeleteMapping("/{id}/members/{userId}")
    public ResponseEntity<Void> removeMember(@PathVariable Long id, @PathVariable Long userId, Authentication auth) {
        service.removeMember(id, userId, auth);
        return ResponseEntity.noContent().build();
    }

    /** El usuario deja de participar de la campaña. */
    @PostMapping("/{id}/leave")
    public ResponseEntity<Void> leave(@PathVariable Long id, Authentication auth) {
        service.leave(id, auth);
        return ResponseEntity.noContent().build();
    }

    /** Genera un código de invitación nuevo; el anterior deja de valer. */
    @PostMapping("/{id}/join-code")
    public CampaignResponse regenerateJoinCode(@PathVariable Long id, Authentication auth) {
        return service.regenerateJoinCode(id, auth);
    }

    @PostMapping("/{id}/transfer-owner")
    public ResponseEntity<Void> transferOwner(@PathVariable Long id, @RequestParam Long toUserId,
                                              Authentication auth) {
        service.transferOwnership(id, toUserId, auth);
        return ResponseEntity.noContent().build();
    }

    // ---- Personajes ----

    @GetMapping("/{id}/characters")
    public List<CampaignCharacterResponse> listCharacters(@PathVariable Long id, Authentication auth) {
        return service.listCampaignCharacters(id, auth);
    }

    @DeleteMapping("/{id}/characters/{characterId}")
    public ResponseEntity<Void> removeCharacter(@PathVariable Long id, @PathVariable Long characterId,
                                                Authentication auth) {
        service.removeCharacterFromCampaign(id, characterId, auth);
        return ResponseEntity.noContent().build();
    }
}
