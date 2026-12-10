package ar.utn.tup.goblinmaster.auth.security;

import ar.utn.tup.goblinmaster.common.i18n.Messages;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import ar.utn.tup.goblinmaster.common.web.SlidingWindowRateLimiter;
import ar.utn.tup.goblinmaster.common.web.SlidingWindowRateLimiter.Rule;

import java.time.Clock;
import java.time.Duration;
import java.util.Locale;

/**
 * Límite de intentos de login y registro, en memoria y con ventana deslizante.
 * <ul>
 *   <li>Login por IP: frena a quien prueba muchas cuentas desde un mismo lugar.</li>
 *   <li>Logins fallidos por email: frena la fuerza bruta sobre una cuenta. Un login correcto
 *       limpia el contador.</li>
 *   <li>Registros por IP: frena la creación masiva de cuentas.</li>
 * </ul>
 * El conteo lo hace {@link SlidingWindowRateLimiter}. La IP sale de X-Forwarded-For porque el backend queda detrás del front
 * y del proxy: no debe exponerse directo a Internet (ver docs/despliegue.md).
 */
@Component
public class AuthRateLimiter {

    private final SlidingWindowRateLimiter limiter;
    private final Rule loginPerIp;
    private final Rule failuresPerEmail;
    private final Rule registerPerIp;

    @org.springframework.beans.factory.annotation.Autowired
    public AuthRateLimiter(@Value("${app.rate-limit.login-per-ip:30}") int loginPerIp,
                           @Value("${app.rate-limit.login-failures-per-email:5}") int failuresPerEmail,
                           @Value("${app.rate-limit.register-per-ip:10}") int registerPerIp) {
        this(Clock.systemUTC(), loginPerIp, failuresPerEmail, registerPerIp);
    }

    AuthRateLimiter(Clock clock, int loginPerIp, int failuresPerEmail, int registerPerIp) {
        this.limiter = new SlidingWindowRateLimiter(clock, Duration.ofHours(1));
        this.loginPerIp = new Rule("login-ip:", loginPerIp, Duration.ofMinutes(10));
        this.failuresPerEmail = new Rule("fail-email:", failuresPerEmail, Duration.ofMinutes(15));
        this.registerPerIp = new Rule("register-ip:", registerPerIp, Duration.ofHours(1));
    }

    /** Cuenta un intento de login y lanza 429 si se pasó algún límite. */
    public void checkLogin(String ip, String email) {
        limiter.check(failuresPerEmail, normalize(email), false, AuthRateLimiter::message);
        limiter.check(loginPerIp, ip, true, AuthRateLimiter::message);
    }

    public void loginFailed(String email) {
        limiter.record(failuresPerEmail, normalize(email));
    }

    public void loginSucceeded(String email) {
        limiter.reset(failuresPerEmail, normalize(email));
    }

    public void checkRegister(String ip) {
        limiter.check(registerPerIp, ip, true, AuthRateLimiter::message);
    }

    /** IP del cliente: el primer salto de X-Forwarded-For (lo agregan el front y el proxy) o la remota. */
    public static String clientIp(HttpServletRequest request) {
        String forwarded = request.getHeader("X-Forwarded-For");
        if (forwarded != null && !forwarded.isBlank()) return forwarded.split(",")[0].trim();
        return request.getRemoteAddr();
    }

    private static String message() {
        return Messages.t("error.auth.tooManyAttempts");
    }

    private static String normalize(String email) {
        return email == null ? "" : email.trim().toLowerCase(Locale.ROOT);
    }
}
