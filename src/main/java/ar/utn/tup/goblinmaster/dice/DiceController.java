package ar.utn.tup.goblinmaster.dice;

import ar.utn.tup.goblinmaster.auth.security.AuthRateLimiter;
import ar.utn.tup.goblinmaster.dice.dto.RollRequest;
import ar.utn.tup.goblinmaster.dice.dto.RollResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/** Tiradas generales (sin campaña). Tirar es público; el historial es de cada usuario. */
@RestController
@RequestMapping("/api/dice")
public class DiceController {

    private final DiceRollService service;
    private final DiceRateLimiter limiter;

    public DiceController(DiceRollService service, DiceRateLimiter limiter) {
        this.service = service;
        this.limiter = limiter;
    }

    /** Con sesión la tirada queda en el historial (201); sin sesión solo se devuelve (200). */
    @PostMapping("/roll")
    public ResponseEntity<RollResponse> roll(@Valid @RequestBody RollRequest req, Authentication auth, HttpServletRequest http) {
        limiter.check(AuthRateLimiter.clientIp(http));
        Authentication user = auth == null || auth instanceof AnonymousAuthenticationToken ? null : auth;
        RollResponse res = service.rollGeneral(req, user);
        return ResponseEntity.status(res.id() == null ? HttpStatus.OK : HttpStatus.CREATED).body(res);
    }

    @GetMapping("/rolls")
    public List<RollResponse> history(@RequestParam(required = false) Integer limit,
                                      @RequestParam(required = false) Long before, Authentication auth) {
        return service.personalHistory(limit, before, auth);
    }

    @DeleteMapping("/rolls")
    public ResponseEntity<Void> clear(Authentication auth) {
        service.clearPersonalHistory(auth);
        return ResponseEntity.noContent().build();
    }
}
