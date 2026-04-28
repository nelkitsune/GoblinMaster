package ar.utn.tup.goblinmaster.users;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.Optional;

@Service
public class UserService {
    private final UserRepository repo;

    public UserService(UserRepository repo) {
        this.repo = repo;
    }

    public Optional<User> findActiveByEmail(String email) {
        return repo.findByEmailAndActiveTrue(email);
    }

    public User getCurrentUser() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || auth.getName() == null) throw new SecurityException("No autenticado");
        return repo.findByEmailAndActiveTrue(auth.getName()).orElseThrow(() -> new UserNotFoundException("Usuario no encontrado"));
    }

    @Transactional
    public User updateUsername(String email, String newUsername) {
        User u = repo.findByEmailAndActiveTrue(email).orElseThrow(() -> new ar.utn.tup.goblinmaster.users.UserNotFoundException("Usuario no encontrado"));
        // comprobar unicidad
        repo.findByUsername(newUsername)
                .filter(existing -> !existing.getId().equals(u.getId()))
                .ifPresent(existing -> { throw new UsernameAlreadyExistsException("Username ya registrado"); });
        u.setUsername(newUsername);
        return repo.save(u);
    }
}
