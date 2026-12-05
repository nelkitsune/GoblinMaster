package ar.utn.tup.goblinmaster.auth.security;

import ar.utn.tup.goblinmaster.common.exception.TooManyRequestsException;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** SE-05: límite de intentos de login y registro. */
class AuthRateLimiterTest {

    /** Reloj que se puede adelantar. */
    static class MutableClock extends Clock {
        Instant now = Instant.parse("2026-12-05T12:00:00Z");
        void advance(Duration d) { now = now.plus(d); }
        @Override public ZoneOffset getZone() { return ZoneOffset.UTC; }
        @Override public Clock withZone(java.time.ZoneId zone) { return this; }
        @Override public Instant instant() { return now; }
    }

    private final MutableClock clock = new MutableClock();
    private final AuthRateLimiter limiter = new AuthRateLimiter(clock, 3, 2, 2);

    @Test
    void limitaLosLoginsPorIpYSeLiberaConElTiempo() {
        for (int i = 0; i < 3; i++) limiter.checkLogin("1.1.1.1", "a" + i + "@x.com");
        assertThatThrownBy(() -> limiter.checkLogin("1.1.1.1", "z@x.com"))
                .isInstanceOf(TooManyRequestsException.class)
                .satisfies(ex -> assertThat(((TooManyRequestsException) ex).getRetryAfterSeconds()).isPositive());
        assertThatCode(() -> limiter.checkLogin("2.2.2.2", "z@x.com")).doesNotThrowAnyException();
        clock.advance(Duration.ofMinutes(11));
        assertThatCode(() -> limiter.checkLogin("1.1.1.1", "z@x.com")).doesNotThrowAnyException();
    }

    @Test
    void bloqueaUnEmailConDemasiadosFallosYUnLoginCorrectoLoLimpia() {
        limiter.loginFailed("Ana@x.com");
        assertThatCode(() -> limiter.checkLogin("1.1.1.1", "ana@x.com")).doesNotThrowAnyException();
        limiter.loginSucceeded("ana@x.com");
        limiter.loginFailed("ana@x.com");
        limiter.loginFailed("ana@x.com");
        assertThatThrownBy(() -> limiter.checkLogin("9.9.9.9", "ANA@x.com")).isInstanceOf(TooManyRequestsException.class);
        clock.advance(Duration.ofMinutes(16));
        assertThatCode(() -> limiter.checkLogin("9.9.9.9", "ana@x.com")).doesNotThrowAnyException();
    }

    @Test
    void limitaLosRegistrosPorIp() {
        limiter.checkRegister("1.1.1.1");
        limiter.checkRegister("1.1.1.1");
        assertThatThrownBy(() -> limiter.checkRegister("1.1.1.1")).isInstanceOf(TooManyRequestsException.class);
    }

    @Test
    void tomaLaIpDelPrimerSaltoDeXForwardedFor() {
        var req = new MockHttpServletRequest();
        req.setRemoteAddr("10.0.0.2");
        assertThat(AuthRateLimiter.clientIp(req)).isEqualTo("10.0.0.2");
        req.addHeader("X-Forwarded-For", "203.0.113.7, 10.0.0.2");
        assertThat(AuthRateLimiter.clientIp(req)).isEqualTo("203.0.113.7");
    }
}
