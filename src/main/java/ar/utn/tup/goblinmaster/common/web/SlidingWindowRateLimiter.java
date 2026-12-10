package ar.utn.tup.goblinmaster.common.web;

import ar.utn.tup.goblinmaster.common.exception.TooManyRequestsException;

import java.time.Clock;
import java.time.Duration;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;

/**
 * Contador en memoria con ventana deslizante, compartido por los límites de pedidos (login,
 * registro, tiradas). Con una sola instancia del backend alcanza; con varias habría que llevarlo a
 * un almacén compartido (Redis).
 */
public class SlidingWindowRateLimiter {

    private static final int MAX_KEYS = 50_000;

    /** Una regla: prefijo de la clave, máximo de eventos y ventana. */
    public record Rule(String prefix, int max, Duration window) {}

    private final Clock clock;
    private final Duration longestWindow;
    private final Map<String, Deque<Long>> hits = new ConcurrentHashMap<>();

    public SlidingWindowRateLimiter(Clock clock, Duration longestWindow) {
        this.clock = clock;
        this.longestWindow = longestWindow;
    }

    /**
     * Lanza 429 (con el mensaje que da {@code message}) si la clave ya llegó al máximo; si no y
     * {@code count} es true, cuenta este evento.
     */
    public void check(Rule rule, String key, boolean count, Supplier<String> message) {
        long now = clock.millis();
        Deque<Long> times = hits.computeIfAbsent(rule.prefix() + key, k -> new ArrayDeque<>());
        synchronized (times) {
            prune(times, now, rule.window());
            if (times.size() >= rule.max()) {
                long retry = Math.max(1, (times.peekFirst() + rule.window().toMillis() - now) / 1000);
                throw new TooManyRequestsException(message.get(), retry);
            }
            if (count) times.addLast(now);
        }
        if (hits.size() > MAX_KEYS) cleanup(now);
    }

    /** Cuenta un evento sin controlar el límite. */
    public void record(Rule rule, String key) {
        long now = clock.millis();
        Deque<Long> times = hits.computeIfAbsent(rule.prefix() + key, k -> new ArrayDeque<>());
        synchronized (times) {
            prune(times, now, rule.window());
            times.addLast(now);
        }
    }

    public void reset(Rule rule, String key) {
        hits.remove(rule.prefix() + key);
    }

    private static void prune(Deque<Long> times, long now, Duration window) {
        while (!times.isEmpty() && times.peekFirst() <= now - window.toMillis()) times.pollFirst();
    }

    /** Descarta las claves sin eventos dentro de la ventana más larga. */
    private void cleanup(long now) {
        hits.entrySet().removeIf(e -> {
            synchronized (e.getValue()) {
                prune(e.getValue(), now, longestWindow);
                return e.getValue().isEmpty();
            }
        });
    }
}
