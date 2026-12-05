package ar.utn.tup.goblinmaster.auth;

import ar.utn.tup.goblinmaster.auth.dto.AuthResponse;
import ar.utn.tup.goblinmaster.auth.dto.LoginRequest;
import ar.utn.tup.goblinmaster.auth.dto.RegisterRequest;
import ar.utn.tup.goblinmaster.users.UserMapper;
import ar.utn.tup.goblinmaster.users.UserService;
import ar.utn.tup.goblinmaster.users.dto.UserDto;
import jakarta.validation.Valid;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/auth")
public class AuthController {

    private final AuthService auth;
    private final UserService userService;

    public AuthController(AuthService auth, UserService userService) {
        this.auth = auth;
        this.userService = userService;
    }

    @PostMapping("/register")
    public AuthResponse register(@Valid @RequestBody RegisterRequest req) {
        return auth.register(req);
    }

    @PostMapping("/login")
    public AuthResponse login(@Valid @RequestBody LoginRequest req) {
        return auth.login(req);
    }

    @GetMapping("/me")
    public UserDto me(Authentication authentication) {
        return UserMapper.toDto(userService.requireActive(authentication));
    }
}
