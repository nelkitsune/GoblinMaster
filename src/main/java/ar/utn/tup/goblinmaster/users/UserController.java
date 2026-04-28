package ar.utn.tup.goblinmaster.users;

import ar.utn.tup.goblinmaster.users.dto.CreateUserRequest;
import ar.utn.tup.goblinmaster.users.dto.UpdateUserRequest;
import ar.utn.tup.goblinmaster.users.dto.UserResponse;
import org.springframework.http.ResponseEntity;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.bind.annotation.*;
import java.util.List;
import jakarta.validation.Valid;
import org.springframework.security.core.Authentication;

@RestController
@RequestMapping("/api/users")
public class UserController {
    private final UserRepository repo;
    private final PasswordEncoder encoder;
    private final UserService userService;

    public UserController(UserRepository repo, PasswordEncoder encoder, UserService userService) {
        this.repo = repo;
        this.encoder = encoder;
        this.userService = userService;
    }

    @GetMapping
    public List<User> getAll() {
        return repo.findAllByActiveTrue();
    }

    @GetMapping("/all")
    public List<User> getAllIncludingInactive() {
        return repo.findAll();
    }

    @PostMapping
    public ResponseEntity<User> create(@RequestBody CreateUserRequest req) {
        // Forzar rol USER y validar unicidad por email/username
        if (repo.findByEmail(req.email()).isPresent()) {
            throw new IllegalArgumentException("Email ya registrado");
        }
        if (repo.findByUsername(req.username()).isPresent()) {
            throw new IllegalArgumentException("Username ya registrado");
        }
        var u = User.builder()
                .username(req.username())
                .email(req.email())
                .password(encoder.encode(req.password()))
                .role(User.Role.USER)
                .build();
        User saved = repo.save(u);
        return ResponseEntity.ok(saved);
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable Long id) {
        User u = repo.findByIdAndActiveTrue(id).orElseThrow();
        u.setActive(false);
        repo.save(u);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/{id}/restore")
    public ResponseEntity<User> restore(@PathVariable Long id) {
        User u = repo.findById(id).orElseThrow();
        u.setActive(true);
        repo.save(u);
        return ResponseEntity.ok(u);
    }

    // New endpoints for authenticated profile
    @GetMapping("/me")
    public ResponseEntity<UserResponse> me(Authentication auth) {
        String email = auth == null ? null : auth.getName();
        if (email == null) throw new SecurityException("No autenticado");
        User u = userService.findActiveByEmail(email).orElseThrow(() -> new UserNotFoundException("Usuario no encontrado"));
        var resp = new UserResponse(u.getId(), u.getUsername(), u.getEmail(), u.getAvatarUrl());
        return ResponseEntity.ok(resp);
    }

    @PatchMapping("/me")
    public ResponseEntity<UserResponse> updateMe(@Valid @RequestBody UpdateUserRequest req, Authentication auth) {
        String email = auth == null ? null : auth.getName();
        if (email == null) throw new SecurityException("No autenticado");
        User updated = userService.updateUsername(email, req.username());
        var resp = new UserResponse(updated.getId(), updated.getUsername(), updated.getEmail(), updated.getAvatarUrl());
        return ResponseEntity.ok(resp);
    }
}
