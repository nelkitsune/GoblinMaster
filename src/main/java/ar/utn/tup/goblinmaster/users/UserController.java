package ar.utn.tup.goblinmaster.users;

import ar.utn.tup.goblinmaster.users.dto.CreateUserRequest;
import ar.utn.tup.goblinmaster.users.dto.UpdatePreferencesRequest;
import ar.utn.tup.goblinmaster.users.dto.UpdateUserRequest;
import ar.utn.tup.goblinmaster.users.dto.UserResponse;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/users")
public class UserController {

    private final UserService userService;
    private final AccountDeletionService accountDeletion;
    private final ar.utn.tup.goblinmaster.auth.security.AuthCookies cookies;
    private final UserMapper userMapper;

    public UserController(UserService userService, AccountDeletionService accountDeletion,
                          ar.utn.tup.goblinmaster.auth.security.AuthCookies cookies, UserMapper userMapper) {
        this.userMapper = userMapper;
        this.userService = userService;
        this.accountDeletion = accountDeletion;
        this.cookies = cookies;
    }

    /**
     * Baja de la propia cuenta, confirmada con la contraseña. Ver {@link AccountDeletionService}
     * para qué pasa con las campañas, el contenido casero y los datos personales.
     */
    @DeleteMapping("/me")
    public org.springframework.http.ResponseEntity<Void> deleteMe(
            @Valid @RequestBody ar.utn.tup.goblinmaster.users.dto.DeleteAccountRequest req, Authentication auth) {
        accountDeletion.deleteOwnAccount(auth, req.password());
        return cookies.cleared(org.springframework.http.ResponseEntity.status(org.springframework.http.HttpStatus.NO_CONTENT)).build();
    }

    // ---- Perfil del usuario autenticado ----

    @GetMapping("/me")
    public UserResponse me(Authentication auth) {
        return userMapper.toResponse(userService.requireActive(auth));
    }

    @PatchMapping("/me")
    public UserResponse updateMe(@Valid @RequestBody UpdateUserRequest req, Authentication auth) {
        User current = userService.requireActive(auth);
        return userMapper.toResponse(userService.updateUsername(current.getEmail(), req.username()));
    }

    /** Preferencias del usuario autenticado: por ahora, el idioma de la interfaz. */
    @PatchMapping("/me/preferences")
    public UserResponse updatePreferences(@Valid @RequestBody UpdatePreferencesRequest req, Authentication auth) {
        User current = userService.requireActive(auth);
        return userMapper.toResponse(userService.updateLocale(current, req.locale()));
    }

    // ---- Administración (solo ADMIN) ----

    @GetMapping
    @PreAuthorize("hasRole('ADMIN')")
    public List<UserResponse> listActive() {
        return userService.listActive().stream().map(userMapper::toResponse).toList();
    }

    @GetMapping("/all")
    @PreAuthorize("hasRole('ADMIN')")
    public List<UserResponse> listAll() {
        return userService.listAll().stream().map(userMapper::toResponse).toList();
    }

    @PostMapping
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<UserResponse> create(@Valid @RequestBody CreateUserRequest req) {
        User saved = userService.createUser(req.username(), req.email(), req.password());
        return ResponseEntity.status(HttpStatus.CREATED).body(userMapper.toResponse(saved));
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Void> deactivate(@PathVariable Long id, Authentication auth) {
        userService.deactivate(id, userService.requireActive(auth));
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/{id}/restore")
    @PreAuthorize("hasRole('ADMIN')")
    public UserResponse restore(@PathVariable Long id) {
        return userMapper.toResponse(userService.restore(id));
    }
}
