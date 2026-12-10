package ar.utn.tup.goblinmaster.treasury.stream;

import ar.utn.tup.goblinmaster.treasury.TreasuryAccess;
import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Executor;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Tiempo real de la tesorería con SSE.
 *
 * <ul>
 *   <li>Cada conexión guarda la autenticación con la que se abrió. En cada evento se vuelven a
 *       resolver la membresía y los permisos ({@link TreasuryEventFilter}): quien dejó la campaña
 *       deja de recibir y su stream se cierra.</li>
 *   <li>Los eventos salen recién después del commit, en un hilo aparte: una transacción que se
 *       deshace no avisa nada, y el pedido que la originó no espera el reparto.</li>
 *   <li>La conexión vence a los {@code app.treasury.stream.timeout-ms} y el navegador reconecta
 *       solo. Al reconectar pasa otra vez por el filtro de JWT: una sesión revocada deja de
 *       recibir, como mucho, al vencer.</li>
 *   <li>Las conexiones viven en memoria: con más de una instancia del backend haría falta un
 *       canal compartido (Redis, por ejemplo).</li>
 * </ul>
 */
@Service
public class TreasuryStreamService {

    private static final Logger log = LoggerFactory.getLogger(TreasuryStreamService.class);

    /** Lo que espera el navegador antes de reconectar. */
    static final long RECONNECT_MS = 3_000;

    private final TreasuryAccess access;
    private final TreasuryEventFilter filter;
    private final Executor executor;
    private final long timeoutMs;
    private final int maxPerUser;

    private final Map<Long, List<Subscriber>> byCampaign = new ConcurrentHashMap<>();
    private final AtomicLong sequence = new AtomicLong();

    public TreasuryStreamService(TreasuryAccess access, TreasuryEventFilter filter,
                                 @Qualifier("treasuryStreamExecutor") Executor executor,
                                 @Value("${app.treasury.stream.timeout-ms:900000}") long timeoutMs,
                                 @Value("${app.treasury.stream.max-per-user:5}") int maxPerUser) {
        this.access = access;
        this.filter = filter;
        this.executor = executor;
        this.timeoutMs = timeoutMs;
        this.maxPerUser = maxPerUser;
    }

    private record Subscriber(long seq, Long campaignId, Long userId, Authentication auth, SseEmitter emitter) {
    }

    // ---------------------------------------------------------------- conexión

    /** Abre el stream. Valida antes que quien pide sea miembro de la campaña (404/403 si no). */
    public SseEmitter subscribe(Long campaignId, Authentication auth) {
        Long userId = access.resolve(campaignId, auth).me().getId();
        SseEmitter emitter = new SseEmitter(timeoutMs);
        Subscriber s = new Subscriber(sequence.incrementAndGet(), campaignId, userId, auth, emitter);
        enforceLimit(userId);
        byCampaign.computeIfAbsent(campaignId, k -> new CopyOnWriteArrayList<>()).add(s);
        emitter.onCompletion(() -> remove(s));
        emitter.onTimeout(() -> close(s));
        emitter.onError(e -> remove(s));
        send(s, SseEmitter.event().name("ready").reconnectTime(RECONNECT_MS).data(Map.of(), MediaType.APPLICATION_JSON));
        return emitter;
    }

    /** Un usuario con demasiadas pestañas abiertas: se cierran las conexiones más viejas. */
    private void enforceLimit(Long userId) {
        List<Subscriber> mine = new ArrayList<>(all().stream().filter(s -> s.userId().equals(userId)).toList());
        mine.sort(Comparator.comparingLong(Subscriber::seq));
        for (int i = 0; i <= mine.size() - maxPerUser; i++) {
            close(mine.get(i));
        }
    }

    // ---------------------------------------------------------------- eventos

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onChanged(TreasuryChanged event) {
        if (byCampaign.getOrDefault(event.campaignId(), List.of()).isEmpty()) {
            return;
        }
        executor.execute(() -> dispatch(event));
    }

    void dispatch(TreasuryChanged event) {
        for (Subscriber s : byCampaign.getOrDefault(event.campaignId(), List.of())) {
            try {
                filter.payloadFor(s.auth(), event).ifPresent(payload -> send(s, SseEmitter.event()
                        .name(event.kind().eventName())
                        .data(payload, MediaType.APPLICATION_JSON)));
            } catch (RuntimeException e) {
                // Ya no es miembro, se dio de baja o falló la base: se cierra; si corresponde, el
                // navegador reconecta y el filtro de JWT y resolve() dan la respuesta real.
                log.debug("Stream de tesorería cerrado para el usuario {}: {}", s.userId(), e.getMessage());
                close(s);
            }
        }
    }

    /** Mantiene viva la conexión a través de proxies que cortan las conexiones inactivas. */
    @Scheduled(fixedDelayString = "${app.treasury.stream.heartbeat-ms:25000}")
    public void heartbeat() {
        for (Subscriber s : all()) {
            send(s, SseEmitter.event().comment("ping"));
        }
    }

    @PreDestroy
    void shutdown() {
        all().forEach(this::close);
    }

    // ---------------------------------------------------------------- auxiliares

    private void send(Subscriber s, SseEmitter.SseEventBuilder event) {
        try {
            s.emitter().send(event);
        } catch (IOException | IllegalStateException e) {
            remove(s); // el cliente se fue
        }
    }

    private void close(Subscriber s) {
        remove(s);
        try {
            s.emitter().complete();
        } catch (RuntimeException ignored) {
            // ya estaba cerrado
        }
    }

    private void remove(Subscriber s) {
        byCampaign.computeIfPresent(s.campaignId(), (k, list) -> {
            list.remove(s);
            return list.isEmpty() ? null : list;
        });
    }

    private List<Subscriber> all() {
        return byCampaign.values().stream().flatMap(List::stream).toList();
    }

    /** Conexiones abiertas en una campaña. */
    public int subscriberCount(Long campaignId) {
        return byCampaign.getOrDefault(campaignId, List.of()).size();
    }
}
