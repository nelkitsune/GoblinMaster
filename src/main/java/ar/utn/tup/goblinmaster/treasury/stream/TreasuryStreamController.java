package ar.utn.tup.goblinmaster.treasury.stream;

import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.MediaType;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

/**
 * {@code GET /api/campaigns/{id}/treasury/stream}: eventos de la tesorería en tiempo real (SSE).
 * Cada evento trae solo ids ({@link TreasuryEventPayload}); el cliente vuelve a pedir los datos.
 * Eventos: {@code ready}, {@code movement}, {@code reveal}, {@code wallet} y {@code settings}.
 */
@RestController
@RequestMapping("/api/campaigns/{campaignId}/treasury")
public class TreasuryStreamController {

    private final TreasuryStreamService streams;

    public TreasuryStreamController(TreasuryStreamService streams) {
        this.streams = streams;
    }

    @GetMapping(value = "/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter stream(@PathVariable Long campaignId, Authentication auth, HttpServletResponse response) {
        // Que ningún proxy junte los eventos antes de mandarlos. "no-transform" evita que el proxy
        // de Next los comprima con gzip (los retenía hasta llenar un bloque); X-Accel-Buffering es
        // para nginx. Con Cache-Control ya puesto, Spring Security no lo reemplaza.
        response.setHeader("Cache-Control", "no-cache, no-store, no-transform");
        response.setHeader("X-Accel-Buffering", "no");
        return streams.subscribe(campaignId, auth);
    }
}
