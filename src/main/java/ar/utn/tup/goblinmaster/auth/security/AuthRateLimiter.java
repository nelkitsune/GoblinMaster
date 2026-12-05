package ar.utn.tup.goblinmaster.auth.security;

import ar.utn.tup.goblinmaster.common.exception.TooManyRequestsException;
import ar.utn.tup.goblinmaster.common.i18n.Messages;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Duration;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Límite de intentos de login y registro, en memoria y con ventana deslizante.
 * <ul>
 *   <li>Login por IP: frena a quien prueba muchas cuentas desde un mismo lugar.</li>
 *   <li>Logins fallidos por email: frena la fuerza bruta sobre una cuenta. Un login correcto
 *       limpia el contador.</li>
 *   <li>Registros por IP: frena la creación masiva de cuentas.</li>
 * </ul>
 * Con una sola instancia del backend alcanza; con varias habría que llevarlo a un almacén
 * compartido (Redis). La IP sale de X-Forwarded-For porque el backend queda detrás del front
 * y del proxy: no debe exponerse directo a Internet (ver docs/despliegue.md).
 */
@Component
public class AuthRateLimiter {

    private static final int MAX_KEYS = 50_000;

    private final Clock clock;
    private final Rule loginPerIp;
    private final Rule failuresPerEmail;
    private final Rule registerPerIp;

    private final Map<String, Deque<Long>> hits = new ConcurrentHashMap<>();

    record Rule(String prefix, int max, Duration window) {}

    @org.springframework.beans.factory.annotation.Autowired
    public AuthRateLimiter(@Value("${app.rate-limit.login-per-ip:30}") int loginPerIp,
                           @Value("${app.rate-limit.login-failures-per-email:5}") int failuresPerEmail,
                           @Value("${app.rate-limit.register-per-ip:10}") int registerPerIp) {
        this(Clock.systemUTC(), loginPerIp, failuresPerEmail, registerPerIp);
    }

    AuthRateLimiter(Clock clock, int loginPerIp, int failuresPerEmail, int registerPerIp) {
        this.clock = clock;
        this.loginPerIp = new Rule("login-ip:", loginPerIp, Duration.ofMinutes(10));
        this.failuresPerEmail = new Rule("fail-email:", failuresPerEmail, Duration.ofMinutes(15));
        this.registerPerIp = new Rule("register-ip:", registerPerIp, Duration.ofHours(1));
    }

    /** Cuenta un intento de login y lanza 429 si se pasó algún límite. */
    public void checkLogin(String ip, String email) {
        check(failuresPerEmail, normalize(email), false);
        check(loginPerIp, ip, true);
    }

    public void loginFailed(String email) {
        record(failuresPerEmail, normalize(email));
    }

    public void loginSucceeded(String email) {
        hits.remove(failuresPerEmail.prefix() + normalize(email));
    }

    public void checkRegister(String ip) {
        check(registerPerIp, ip, true);
    }

    /** IP del cliente: el primer salto de X-Forwarded-For (lo agregan el front y el proxy) o la remota. */
    public static String clientIp(HttpServletRequest request) {
        String forwarded = request.getHeader("X-Forwarded-For");
        if (forwarded != null && !forwarded.isBlank()) return forwarded.split(",")[0].trim();
        return request.getRemoteAddr();
    }

    private void check(Rule rule, String key, boolean count) {
        long now = clock.millis();
        Deque<Long> times = hits.computeIfAbsent(rule.prefix() + key, k -> new ArrayDeque<>());
        synchronized (times) {
            prune(times, now, rule.window());
            if (times.size() >= rule.max()) {
                long retry = Math.max(1, (times.peekFirst() + rule.window().toMillis() - now) / 1000);
                throw new TooManyRequestsException(Messages.t("error.auth.tooManyAttempts"), retry);
            }
            if (count) times.addLast(now);
        }
        if (hits.size() > MAX_KEYS) cleanup(now);
    }

    private void record(Rule rule, String key) {
        long now = clock.millis();
        Deque<Long> times = hits.computeIfAbsent(rule.prefix() + key, k -> new ArrayDeque<>());
        synchronized (times) {
            prune(times, now, rule.window());
            times.addLast(now);
        }
    }

    private static void prune(Deque<Long> times, long now, Duration window) {
        while (!times.isEmpty() && times.peekFirst() <= now - window.toMillis()) times.pollFirst();
    }

    /** Descarta las claves sin intentos recientes (la ventana más larga es de una hora). */
    private void cleanup(long now) {
        hits.entrySet().removeIf(e -> {
            synchronized (e.getValue()) {
                prune(e.getValue(), now, Duration.ofHours(1));
                return e.getValue().isEmpty();
            }
        });
    }

    private static String normalize(String email) {
        return email == null ? "" : email.trim().toLowerCase(Locale.ROOT);
    }
}
