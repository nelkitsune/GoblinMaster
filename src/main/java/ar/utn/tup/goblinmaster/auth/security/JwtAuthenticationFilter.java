package ar.utn.tup.goblinmaster.auth.security;

import ar.utn.tup.goblinmaster.auth.AppUserDetailsService;
import ar.utn.tup.goblinmaster.auth.JwtService;
import ar.utn.tup.goblinmaster.users.User;
import ar.utn.tup.goblinmaster.users.UserRepository;
import io.jsonwebtoken.JwtException;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

/**
 * Autentica la petición con el JWT de la cookie {@code gm_session} (el navegador) o, si no hay
 * cookie, del header "Authorization: Bearer &lt;token&gt;" (clientes de API y tests).
 * <p>
 * El token vale si la firma es correcta, no venció, la cuenta está activa y no dada de baja, y
 * su versión de sesión ({@code tv}) coincide con la del usuario. Si no, la petición sigue como
 * anónima y Spring Security responde 401 cuando la ruta lo requiere.
 */
@Component
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    private final JwtService jwtService;
    private final UserRepository users;

    public JwtAuthenticationFilter(JwtService jwtService, UserRepository users) {
        this.jwtService = jwtService;
        this.users = users;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String path = request.getServletPath();
        return "/auth/login".equals(path) || "/auth/register".equals(path);
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String token = resolveToken(request);
        if (token != null && SecurityContextHolder.getContext().getAuthentication() == null) {
            try {
                String email = jwtService.extractUsername(token);
                int tokenVersion = jwtService.extractTokenVersion(token);
                User u = users.findByEmail(email).orElse(null);
                if (u != null && u.getTokenVersion() == tokenVersion) {
                    UserDetails user = AppUserDetailsService.toDetails(u);
                    if (user.isEnabled()) {
                        var auth = new UsernamePasswordAuthenticationToken(user, null, user.getAuthorities());
                        auth.setDetails(new WebAuthenticationDetailsSource().buildDetails(request));
                        SecurityContextHolder.getContext().setAuthentication(auth);
                    }
                }
            } catch (JwtException | IllegalArgumentException ex) {
                // Token inválido o vencido: se continúa sin autenticar.
                SecurityContextHolder.clearContext();
            }
        }
        chain.doFilter(request, response);
    }

    private static String resolveToken(HttpServletRequest request) {
        String fromCookie = AuthCookies.readSession(request);
        if (fromCookie != null) return fromCookie;
        String header = request.getHeader("Authorization");
        if (StringUtils.hasText(header) && header.startsWith("Bearer ")) return header.substring(7);
        return null;
    }
}
