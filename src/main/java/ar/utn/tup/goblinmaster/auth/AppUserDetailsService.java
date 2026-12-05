package ar.utn.tup.goblinmaster.auth;

import ar.utn.tup.goblinmaster.common.i18n.Messages;
import ar.utn.tup.goblinmaster.users.User;
import ar.utn.tup.goblinmaster.users.UserRepository;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;

/**
 * Carga el usuario por email (el "username" de Spring Security).
 * El rol se toma siempre de la base de datos y las cuentas inactivas quedan deshabilitadas.
 */
@Service
public class AppUserDetailsService implements UserDetailsService {

    private final UserRepository repo;

    public AppUserDetailsService(UserRepository repo) {
        this.repo = repo;
    }

    @Override
    public UserDetails loadUserByUsername(String email) throws UsernameNotFoundException {
        User u = repo.findByEmail(email)
                .orElseThrow(() -> new UsernameNotFoundException(Messages.t("error.user.notFound")));
        return toDetails(u);
    }

    /** Usuario de Spring Security. Una cuenta inactiva o dada de baja queda deshabilitada. */
    public static UserDetails toDetails(User u) {
        return org.springframework.security.core.userdetails.User
                .withUsername(u.getEmail())
                .password(u.getPassword())
                .roles(u.getRole().name())
                .disabled(!u.isActive() || u.getDeletedAt() != null)
                .build();
    }
}
