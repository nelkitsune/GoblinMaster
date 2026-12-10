package ar.utn.tup.goblinmaster.treasury;

import ar.utn.tup.goblinmaster.treasury.dto.*;
import jakarta.validation.Valid;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.time.Instant;
import java.util.List;

/**
 * Tesorería de una campaña. Todos los permisos se validan en los servicios. Las operaciones
 * que mueven dinero piden el header {@code Idempotency-Key}: repetir la misma clave con el mismo
 * pedido devuelve el movimiento original (200) en lugar de registrarlo dos veces.
 */
@RestController
@RequestMapping("/api/campaigns/{campaignId}/treasury")
public class TreasuryController {

    static final String IDEMPOTENCY_HEADER = "Idempotency-Key";

    private final WalletProvisioner provisioner;
    private final TreasuryService treasury;
    private final MovementService movements;

    public TreasuryController(WalletProvisioner provisioner, TreasuryService treasury, MovementService movements) {
        this.provisioner = provisioner;
        this.treasury = treasury;
        this.movements = movements;
    }

    @GetMapping
    public TreasurySummaryResponse summary(@PathVariable Long campaignId, Authentication auth) {
        provisioner.ensureCharacterWallets(campaignId, auth);
        return treasury.summary(campaignId, auth);
    }

    @PatchMapping("/settings")
    public SettingsResponse settings(@PathVariable Long campaignId, @Valid @RequestBody SettingsRequest req,
                                     Authentication auth) {
        return treasury.updateSettings(campaignId, req, auth);
    }

    // ---------------------------------------------------------------- monederos

    @GetMapping("/wallets/{walletId}")
    public WalletResponse wallet(@PathVariable Long campaignId, @PathVariable Long walletId, Authentication auth) {
        return treasury.wallet(campaignId, walletId, auth);
    }

    @PatchMapping("/wallets/{walletId}/visibility")
    public WalletResponse visibility(@PathVariable Long campaignId, @PathVariable Long walletId,
                                     @Valid @RequestBody VisibilityRequest req, Authentication auth) {
        return treasury.updateVisibility(campaignId, walletId, req, auth);
    }

    @PostMapping("/wallets")
    public ResponseEntity<WalletResponse> createEntity(@PathVariable Long campaignId,
                                                       @Valid @RequestBody EntityWalletRequest req, Authentication auth) {
        return ResponseEntity.status(HttpStatus.CREATED).body(treasury.createEntity(campaignId, req, auth));
    }

    @PatchMapping("/wallets/{walletId}")
    public WalletResponse updateEntity(@PathVariable Long campaignId, @PathVariable Long walletId,
                                       @Valid @RequestBody EntityWalletRequest req, Authentication auth) {
        return treasury.updateEntity(campaignId, walletId, req, auth);
    }

    @PostMapping("/wallets/{walletId}/archive")
    public WalletResponse archive(@PathVariable Long campaignId, @PathVariable Long walletId, Authentication auth) {
        return treasury.setEntityActive(campaignId, walletId, false, auth);
    }

    @PostMapping("/wallets/{walletId}/restore")
    public WalletResponse restore(@PathVariable Long campaignId, @PathVariable Long walletId, Authentication auth) {
        return treasury.setEntityActive(campaignId, walletId, true, auth);
    }

    // ---------------------------------------------------------------- movimientos

    @PostMapping("/movements")
    public ResponseEntity<MovementResponse> execute(@PathVariable Long campaignId,
                                                    @Valid @RequestBody MovementRequest req,
                                                    @RequestHeader(value = IDEMPOTENCY_HEADER, required = false) String key,
                                                    Authentication auth) {
        return respond(movements.execute(campaignId, req, key, auth));
    }

    @PostMapping("/movements/preview")
    public PreviewResponse preview(@PathVariable Long campaignId, @Valid @RequestBody MovementRequest req,
                                   Authentication auth) {
        return movements.preview(campaignId, req, auth);
    }

    @PostMapping("/movements/{movementId}/correct")
    public ResponseEntity<MovementResponse> correct(@PathVariable Long campaignId, @PathVariable Long movementId,
                                                    @Valid @RequestBody(required = false) CorrectionRequest req,
                                                    @RequestHeader(value = IDEMPOTENCY_HEADER, required = false) String key,
                                                    Authentication auth) {
        return respond(movements.correct(campaignId, movementId, req, key, auth));
    }

    /** Revela a los jugadores un robo oculto (y su corrección). Solo el director. */
    @PostMapping("/movements/{movementId}/reveal")
    public MovementResponse reveal(@PathVariable Long campaignId, @PathVariable Long movementId, Authentication auth) {
        return movements.reveal(campaignId, movementId, auth);
    }

    /** Historial, del más nuevo al más viejo. {@code before}: id del último movimiento ya recibido. */
    @GetMapping("/movements")
    public List<MovementResponse> history(@PathVariable Long campaignId,
                                          @RequestParam(required = false) Long walletId,
                                          @RequestParam(required = false) Long characterId,
                                          @RequestParam(required = false) MovementType type,
                                          @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant from,
                                          @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant to,
                                          @RequestParam(required = false) Long before,
                                          @RequestParam(required = false) Integer limit,
                                          Authentication auth) {
        return movements.history(campaignId, walletId, characterId, type, from, to, before, limit, auth);
    }

    private static ResponseEntity<MovementResponse> respond(MovementService.Result r) {
        return ResponseEntity.status(r.created() ? HttpStatus.CREATED : HttpStatus.OK).body(r.movement());
    }
}
