package ar.utn.tup.goblinmaster.campaigns.xplog.controller;

import ar.utn.tup.goblinmaster.campaigns.xplog.dto.CreateSessionXpLogRequest;
import ar.utn.tup.goblinmaster.campaigns.xplog.dto.SessionXpLogResponse;
import ar.utn.tup.goblinmaster.campaigns.xplog.service.SessionXpLogService;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

/**
 * Registro de experiencia por sesión.
 * Lo ven todos los miembros de la campaña; solo el dueño puede crear registros.
 */
@RestController
@RequestMapping("/api/campaigns/{campaignId}/xp-logs")
public class SessionXpLogController {

    private final SessionXpLogService service;

    public SessionXpLogController(SessionXpLogService service) {
        this.service = service;
    }

    /**
     * El autor se toma del token. El parámetro createdByUserId se acepta por
     * compatibilidad con clientes anteriores, pero se ignora.
     */
    @PostMapping
    public ResponseEntity<SessionXpLogResponse> create(@PathVariable Long campaignId,
                                                       @RequestParam(required = false) Long createdByUserId,
                                                       @Valid @RequestBody CreateSessionXpLogRequest req,
                                                       Authentication auth) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.createLog(campaignId, req, auth));
    }

    @GetMapping
    public Page<SessionXpLogResponse> list(@PathVariable Long campaignId,
                                           @PageableDefault(size = 10) Pageable pageable,
                                           Authentication auth) {
        return service.listLogs(campaignId, pageable, auth);
    }

    @GetMapping("/by-participant/{userId}")
    public Page<SessionXpLogResponse> listByParticipant(@PathVariable Long campaignId,
                                                        @PathVariable Long userId,
                                                        @PageableDefault(size = 10) Pageable pageable,
                                                        Authentication auth) {
        return service.listLogsByParticipantUserId(campaignId, userId, pageable, auth);
    }
}
