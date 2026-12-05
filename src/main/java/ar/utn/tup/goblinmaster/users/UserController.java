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

    public UserController(UserService userService) {
        this.userService = userService;
    }

    // ---- Perfil del usuario autenticado ----

    @GetMapping("/me")
    public UserResponse me(Authentication auth) {
        return UserMapper.toResponse(userService.requireActive(auth));
    }

    @PatchMapping("/me")
    public UserResponse updateMe(@Valid @RequestBody UpdateUserRequest req, Authentication auth) {
        User current = userService.requireActive(auth);
        return UserMapper.toResponse(userService.updateUsername(current.getEmail(), req.username()));
    }

    /** Preferencias del usuario autenticado: por ahora, el idioma de la interfaz. */
    @PatchMapping("/me/preferences")
    public UserResponse updatePreferences(@Valid @RequestBody UpdatePreferencesRequest req, Authentication auth) {
        User current = userService.requireActive(auth);
        return UserMapper.toResponse(userService.updateLocale(current, req.locale()));
    }

    // ---- Administración (solo ADMIN) ----

    @GetMapping
    @PreAuthorize("hasRole('ADMIN')")
    public List<UserResponse> listActive() {
        return userService.listActive().stream().map(UserMapper::toResponse).toList();
    }

    @GetMapping("/all")
    @PreAuthorize("hasRole('ADMIN')")
    public List<UserResponse> listAll() {
        return userService.listAll().stream().map(UserMapper::toResponse).toList();
    }

    @PostMapping
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<UserResponse> create(@Valid @RequestBody CreateUserRequest req) {
        User saved = userService.createUser(req.username(), req.email(), req.password());
        return ResponseEntity.status(HttpStatus.CREATED).body(UserMapper.toResponse(saved));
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
        return UserMapper.toResponse(userService.restore(id));
    }
}
