package ar.utn.tup.goblinmaster.auth;

import ar.utn.tup.goblinmaster.common.i18n.Messages;
import ar.utn.tup.goblinmaster.auth.dto.AuthResponse;
import ar.utn.tup.goblinmaster.auth.dto.LoginRequest;
import ar.utn.tup.goblinmaster.auth.dto.RegisterRequest;
import ar.utn.tup.goblinmaster.users.User;
import ar.utn.tup.goblinmaster.users.UserMapper;
import ar.utn.tup.goblinmaster.users.UserRepository;
import ar.utn.tup.goblinmaster.users.UserService;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuthService {

    private final UserService userService;
    private final UserRepository users;
    private final AuthenticationManager authManager;
    private final JwtService jwt;
    private final String termsVersion;
    private final UserMapper userMapper;

    public AuthService(UserService userService, UserRepository users, AuthenticationManager authManager,
                       JwtService jwt,
                       @org.springframework.beans.factory.annotation.Value("${app.legal.terms-version}") String termsVersion,
                       UserMapper userMapper) {
        this.userMapper = userMapper;
        this.userService = userService;
        this.users = users;
        this.authManager = authManager;
        this.jwt = jwt;
        this.termsVersion = termsVersion;
    }

    /** Sesión recién abierta: el token va a la cookie y el usuario al cuerpo de la respuesta. */
    public record Session(String token, AuthResponse body) {}

    public Session register(RegisterRequest req) {
        // RegisterRequest exige acceptTerms = true: se guarda qué versión aceptó y cuándo.
        User u = userService.createUser(req.username(), req.email(), req.password(), termsVersion);
        return buildResponse(u);
    }

    /**
     * Valida credenciales. Email inexistente, contraseña incorrecta y cuenta inactiva
     * devuelven el mismo error para no revelar qué cuentas existen.
     */
    public Session login(LoginRequest req) {
        String email = req.email().trim().toLowerCase(java.util.Locale.ROOT);
        Authentication authentication = authManager.authenticate(
                new UsernamePasswordAuthenticationToken(email, req.password()));
        User u = users.findByEmail(authentication.getName())
                .orElseThrow(() -> new BadCredentialsException(Messages.t("error.auth.badCredentials")));
        return buildResponse(u);
    }

    /**
     * Cierra la sesión en todos los dispositivos: al incrementar la versión de sesión, los JWT
     * emitidos antes dejan de valer aunque no hayan vencido.
     */
    @Transactional
    public void logoutEverywhere(Authentication auth) {
        if (auth == null || !auth.isAuthenticated()) return;
        users.findByEmail(auth.getName()).ifPresent(u -> {
            u.setTokenVersion(u.getTokenVersion() + 1);
            users.save(u);
        });
    }

    public long sessionDurationMs() {
        return jwt.getExpirationMs();
    }

    private Session buildResponse(User u) {
        String token = jwt.generateToken(u.getEmail(), u.getRole().name(), u.getTokenVersion());
        return new Session(token, new AuthResponse(userMapper.toDto(u)));
    }
}
