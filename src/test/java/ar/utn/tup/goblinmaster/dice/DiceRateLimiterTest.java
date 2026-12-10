package ar.utn.tup.goblinmaster.dice;

import ar.utn.tup.goblinmaster.common.exception.TooManyRequestsException;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** DR-12: el límite de tiradas por IP y su ventana de un minuto. */
class DiceRateLimiterTest {

    @Test
    void frenaDespuesDelMaximoYSeLiberaAlPasarElMinuto() {
        Instant start = Instant.parse("2026-12-08T12:00:00Z");
        Clock[] clock = {Clock.fixed(start, ZoneOffset.UTC)};
        Clock moving = new Clock() {
            @Override public ZoneOffset getZone() { return ZoneOffset.UTC; }
            @Override public Clock withZone(java.time.ZoneId zone) { return this; }
            @Override public Instant instant() { return clock[0].instant(); }
        };
        DiceRateLimiter limiter = new DiceRateLimiter(moving, 3);
        for (int i = 0; i < 3; i++) limiter.check("10.0.0.1");
        assertThatThrownBy(() -> limiter.check("10.0.0.1")).isInstanceOf(TooManyRequestsException.class);
        assertThatCode(() -> limiter.check("10.0.0.2")).doesNotThrowAnyException();
        clock[0] = Clock.fixed(start.plusSeconds(61), ZoneOffset.UTC);
        assertThatCode(() -> limiter.check("10.0.0.1")).doesNotThrowAnyException();
    }
}
