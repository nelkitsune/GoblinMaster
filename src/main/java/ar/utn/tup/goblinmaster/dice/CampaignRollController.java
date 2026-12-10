package ar.utn.tup.goblinmaster.dice;

import ar.utn.tup.goblinmaster.auth.security.AuthRateLimiter;
import ar.utn.tup.goblinmaster.dice.dto.CampaignRollRequest;
import ar.utn.tup.goblinmaster.dice.dto.GroupRollRequest;
import ar.utn.tup.goblinmaster.dice.dto.RollResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/** Tiradas de una campaña: individuales, grupales (director) e historial filtrado por rol. */
@RestController
@RequestMapping("/api/campaigns/{campaignId}/rolls")
public class CampaignRollController {

    private final DiceRollService service;
    private final DiceRateLimiter limiter;

    public CampaignRollController(DiceRollService service, DiceRateLimiter limiter) {
        this.service = service;
        this.limiter = limiter;
    }

    @PostMapping
    public ResponseEntity<RollResponse> roll(@PathVariable Long campaignId, @Valid @RequestBody CampaignRollRequest req,
                                             Authentication auth, HttpServletRequest http) {
        limiter.check(AuthRateLimiter.clientIp(http));
        return ResponseEntity.status(HttpStatus.CREATED).body(service.rollInCampaign(campaignId, req, auth));
    }

    @PostMapping("/group")
    public ResponseEntity<RollResponse> group(@PathVariable Long campaignId, @Valid @RequestBody GroupRollRequest req,
                                              Authentication auth, HttpServletRequest http) {
        limiter.check(AuthRateLimiter.clientIp(http));
        return ResponseEntity.status(HttpStatus.CREATED).body(service.rollGroup(campaignId, req, auth));
    }

    /** {@code filter}: all (por defecto), public, secret (solo el director) o mine. */
    @GetMapping
    public List<RollResponse> history(@PathVariable Long campaignId,
                                      @RequestParam(required = false) String filter,
                                      @RequestParam(required = false) Integer limit,
                                      @RequestParam(required = false) Long before,
                                      Authentication auth) {
        return service.campaignHistory(campaignId, filter, limit, before, auth);
    }

    @GetMapping("/{rollId}")
    public RollResponse get(@PathVariable Long campaignId, @PathVariable Long rollId, Authentication auth) {
        return service.campaignRoll(campaignId, rollId, auth);
    }
}
