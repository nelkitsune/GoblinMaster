package ar.utn.tup.goblinmaster.users;

import ar.utn.tup.goblinmaster.common.exception.BadRequestException;
import ar.utn.tup.goblinmaster.common.i18n.Messages;
import ar.utn.tup.goblinmaster.common.i18n.AppLocale;
import ar.utn.tup.goblinmaster.common.exception.ConflictException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.util.List;
import java.util.Optional;

@Service
public class UserService {

    private static final String CODE_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
    private static final SecureRandom RANDOM = new SecureRandom();

    private final UserRepository repo;
    private final PasswordEncoder encoder;

    public UserService(UserRepository repo, PasswordEncoder encoder) {
        this.repo = repo;
        this.encoder = encoder;
    }

    public Optional<User> findActiveByEmail(String email) {
        return repo.findByEmailAndActiveTrue(email);
    }

    /** Usuario autenticado de la petición actual. */
    public User getCurrentUser() {
        return requireActive(SecurityContextHolder.getContext().getAuthentication());
    }

    /** Usuario activo asociado a la autenticación recibida. */
    public User requireActive(Authentication auth) {
        if (auth == null || auth.getName() == null) {
            throw new SecurityException(Messages.t("error.auth.required"));
        }
        return repo.findByEmailAndActiveTrue(auth.getName())
                .orElseThrow(() -> new UserNotFoundException(Messages.t("error.user.notFound")));
    }

    public static boolean isAdmin(User user) {
        return user != null && user.getRole() == User.Role.ADMIN;
    }

    /** Crea un usuario con rol USER validando que email y username sean únicos. */
    @Transactional
    public User createUser(String username, String email, String rawPassword) {
        return createUser(username, email, rawPassword, null);
    }

    /**
     * Crea una cuenta. Con {@code termsVersion} deja constancia de que el usuario aceptó esa versión
     * de los Términos y la Política de privacidad (registro propio); un ADMIN crea cuentas sin ella.
     */
    public User createUser(String username, String email, String rawPassword, String termsVersion) {
        String normalizedEmail = email.trim().toLowerCase();
        String normalizedUsername = username.trim();
        if (repo.findByEmail(normalizedEmail).isPresent()) {
            throw new ConflictException(Messages.t("error.user.emailTaken"));
        }
        if (repo.findByUsername(normalizedUsername).isPresent()) {
            throw new UsernameAlreadyExistsException(Messages.t("error.user.usernameTaken"));
        }
        User u = User.builder()
                .username(normalizedUsername)
                .email(normalizedEmail)
                .password(encoder.encode(rawPassword))
                .role(User.Role.USER)
                .userCode(generateUniqueUserCode())
                // El idioma con el que se registró (el de la interfaz en ese momento).
                .locale(AppLocale.current())
                .termsVersion(termsVersion)
                .termsAcceptedAt(termsVersion == null ? null : java.time.Instant.now())
                .build();
        return repo.save(u);
    }

    @Transactional
    public User updateUsername(String email, String newUsername) {
        User u = repo.findByEmailAndActiveTrue(email)
                .orElseThrow(() -> new UserNotFoundException(Messages.t("error.user.notFound")));
        String username = newUsername.trim();
        repo.findByUsername(username)
                .filter(existing -> !existing.getId().equals(u.getId()))
                .ifPresent(existing -> { throw new UsernameAlreadyExistsException(Messages.t("error.user.usernameTaken")); });
        u.setUsername(username);
        return repo.save(u);
    }

    /** Guarda el idioma preferido de la interfaz ("es" o "en"). */
    @Transactional
    public User updateLocale(User user, String locale) {
        user.setLocale(locale);
        return repo.save(user);
    }

    /** Pone el avatar (ya subido al servicio de imágenes) y devuelve el anterior, o null. */
    @Transactional
    public ar.utn.tup.goblinmaster.common.images.Image setAvatar(Long userId,
            ar.utn.tup.goblinmaster.common.images.Image image) {
        User user = repo.findById(userId)
                .filter(User::isActive)
                .orElseThrow(() -> new SecurityException(Messages.t("error.auth.required")));
        var previous = user.getAvatarImage();
        user.setAvatarImage(image);
        repo.save(user);
        return previous;
    }

    // ---- Administración ----

    @Transactional(readOnly = true)
    public List<User> listActive() {
        return repo.findAllByActiveTrue();
    }

    @Transactional(readOnly = true)
    public List<User> listAll() {
        return repo.findAll();
    }

    @Transactional
    public void deactivate(Long id, User requester) {
        User u = repo.findByIdAndActiveTrue(id)
                .orElseThrow(() -> new UserNotFoundException(Messages.t("error.user.notFound")));
        if (u.getId().equals(requester.getId())) {
            throw new BadRequestException(Messages.t("error.user.deactivateSelf"));
        }
        u.setActive(false);
        repo.save(u);
    }

    @Transactional
    public User restore(Long id) {
        User u = repo.findById(id).orElseThrow(() -> new UserNotFoundException(Messages.t("error.user.notFound")));
        // Una cuenta dada de baja por su titular está anonimizada: no se puede reactivar.
        if (u.getDeletedAt() != null) throw new UserNotFoundException(Messages.t("error.user.notFound"));
        u.setActive(true);
        return repo.save(u);
    }

    private String generateUniqueUserCode() {
        for (int attempt = 0; attempt < 10; attempt++) {
            StringBuilder sb = new StringBuilder("USR-");
            for (int i = 0; i < 8; i++) sb.append(CODE_ALPHABET.charAt(RANDOM.nextInt(CODE_ALPHABET.length())));
            String code = sb.toString();
            if (repo.findByUserCode(code).isEmpty()) return code;
        }
        throw new IllegalStateException(Messages.t("error.user.codeGeneration"));
    }
}
