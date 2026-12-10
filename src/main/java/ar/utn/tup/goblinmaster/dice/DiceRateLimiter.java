package ar.utn.tup.goblinmaster.dice;

import ar.utn.tup.goblinmaster.common.i18n.Messages;
import ar.utn.tup.goblinmaster.common.web.SlidingWindowRateLimiter;
import ar.utn.tup.goblinmaster.common.web.SlidingWindowRateLimiter.Rule;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Duration;

/**
 * Límite de tiradas por IP. La tirada general es pública (no pide sesión), así que sin esto
 * cualquiera podría usar el backend como generador de números sin freno.
 */
@Component
public class DiceRateLimiter {

    private final SlidingWindowRateLimiter limiter;
    private final Rule perIp;

    @Autowired
    public DiceRateLimiter(@Value("${app.rate-limit.dice-per-minute:120}") int perMinute) {
        this(Clock.systemUTC(), perMinute);
    }

    DiceRateLimiter(Clock clock, int perMinute) {
        this.limiter = new SlidingWindowRateLimiter(clock, Duration.ofMinutes(1));
        this.perIp = new Rule("dice-ip:", perMinute, Duration.ofMinutes(1));
    }

    public void check(String ip) {
        limiter.check(perIp, ip, true, () -> Messages.t("error.dice.tooMany"));
    }
}
