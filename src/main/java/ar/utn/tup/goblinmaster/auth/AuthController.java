package ar.utn.tup.goblinmaster.auth;

import ar.utn.tup.goblinmaster.auth.dto.AuthResponse;
import ar.utn.tup.goblinmaster.auth.dto.LoginRequest;
import ar.utn.tup.goblinmaster.auth.dto.RegisterRequest;
import ar.utn.tup.goblinmaster.auth.security.AuthCookies;
import ar.utn.tup.goblinmaster.auth.security.AuthRateLimiter;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.security.core.AuthenticationException;
import ar.utn.tup.goblinmaster.users.UserMapper;
import ar.utn.tup.goblinmaster.users.UserService;
import ar.utn.tup.goblinmaster.users.dto.UserDto;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

/**
 * Login, registro y cierre de sesión. La sesión viaja en la cookie HttpOnly {@code gm_session}
 * (ver {@link AuthCookies}); el cuerpo solo trae el usuario.
 */
@RestController
@RequestMapping("/auth")
public class AuthController {

    private final AuthService auth;
    private final UserService userService;
    private final AuthCookies cookies;
    private final AuthRateLimiter limiter;
    private final UserMapper userMapper;

    public AuthController(AuthService auth, UserService userService, AuthCookies cookies, AuthRateLimiter limiter,
                          UserMapper userMapper) {
        this.userMapper = userMapper;
        this.auth = auth;
        this.userService = userService;
        this.cookies = cookies;
        this.limiter = limiter;
    }

    @PostMapping("/register")
    public ResponseEntity<AuthResponse> register(@Valid @RequestBody RegisterRequest req, HttpServletRequest http) {
        limiter.checkRegister(AuthRateLimiter.clientIp(http));
        return withSession(auth.register(req));
    }

    @PostMapping("/login")
    public ResponseEntity<AuthResponse> login(@Valid @RequestBody LoginRequest req, HttpServletRequest http) {
        limiter.checkLogin(AuthRateLimiter.clientIp(http), req.email());
        try {
            AuthService.Session session = auth.login(req);
            limiter.loginSucceeded(req.email());
            return withSession(session);
        } catch (AuthenticationException ex) {
            limiter.loginFailed(req.email());
            throw ex;
        }
    }

    /** Cierra la sesión en todos los dispositivos y borra las cookies. Siempre responde 204. */
    @PostMapping("/logout")
    public ResponseEntity<Void> logout(Authentication authentication) {
        auth.logoutEverywhere(authentication);
        return cookies.cleared(ResponseEntity.status(org.springframework.http.HttpStatus.NO_CONTENT)).build();
    }

    @GetMapping("/me")
    public UserDto me(Authentication authentication) {
        return userMapper.toDto(userService.requireActive(authentication));
    }

    private ResponseEntity<AuthResponse> withSession(AuthService.Session session) {
        return cookies.withSession(ResponseEntity.ok(), session.token(), auth.sessionDurationMs()).body(session.body());
    }
}
