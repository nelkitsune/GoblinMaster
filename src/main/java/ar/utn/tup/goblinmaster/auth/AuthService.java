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
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.stereotype.Service;

@Service
public class AuthService {

    private final UserService userService;
    private final UserRepository users;
    private final AuthenticationManager authManager;
    private final AppUserDetailsService userDetailsService;
    private final JwtService jwt;

    public AuthService(UserService userService, UserRepository users, AuthenticationManager authManager,
                       AppUserDetailsService userDetailsService, JwtService jwt) {
        this.userService = userService;
        this.users = users;
        this.authManager = authManager;
        this.userDetailsService = userDetailsService;
        this.jwt = jwt;
    }

    public AuthResponse register(RegisterRequest req) {
        User u = userService.createUser(req.username(), req.email(), req.password());
        return buildResponse(u);
    }

    /**
     * Valida credenciales. Email inexistente, contraseña incorrecta y cuenta inactiva
     * devuelven el mismo error para no revelar qué cuentas existen.
     */
    public AuthResponse login(LoginRequest req) {
        String email = req.email().trim();
        Authentication authentication = authManager.authenticate(
                new UsernamePasswordAuthenticationToken(email, req.password()));
        User u = users.findByEmail(authentication.getName())
                .orElseThrow(() -> new BadCredentialsException(Messages.t("error.auth.badCredentials")));
        return buildResponse(u);
    }

    private AuthResponse buildResponse(User u) {
        UserDetails details = userDetailsService.loadUserByUsername(u.getEmail());
        String token = jwt.generateToken(details, u.getRole().name());
        return new AuthResponse(token, UserMapper.toDto(u));
    }
}
