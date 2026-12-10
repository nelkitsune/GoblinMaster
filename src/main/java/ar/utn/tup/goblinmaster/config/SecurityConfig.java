package ar.utn.tup.goblinmaster.config;

import ar.utn.tup.goblinmaster.auth.security.AuthCookies;
import ar.utn.tup.goblinmaster.auth.security.CsrfCookieFilter;
import ar.utn.tup.goblinmaster.auth.security.JsonSecurityHandlers;
import ar.utn.tup.goblinmaster.auth.security.JwtAuthenticationFilter;
import jakarta.servlet.DispatcherType;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.AuthenticationProvider;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.config.annotation.authentication.configuration.AuthenticationConfiguration;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.security.web.authentication.session.NullAuthenticatedSessionStrategy;
import org.springframework.security.web.authentication.www.BasicAuthenticationFilter;
import org.springframework.security.web.csrf.CookieCsrfTokenRepository;
import org.springframework.security.web.header.writers.ReferrerPolicyHeaderWriter;
import org.springframework.security.web.header.writers.StaticHeadersWriter;
import org.springframework.security.web.csrf.CsrfTokenRequestAttributeHandler;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import java.util.Arrays;
import java.util.List;

import static org.springframework.security.config.Customizer.withDefaults;

/**
 * Seguridad HTTP: API sin estado con JWT.
 *
 * El navegador manda el JWT en la cookie HttpOnly {@code gm_session}. Como una cookie viaja sola,
 * las peticiones que la traen exigen además el token CSRF (patrón "double submit": cookie
 * {@code XSRF-TOKEN} legible por el front y header {@code X-XSRF-TOKEN}). Las peticiones sin
 * cookie de sesión (anónimas o con "Authorization: Bearer") no lo necesitan.
 *
 * Contenido oficial (conjuros, dotes, reglas) es de lectura pública; el resto requiere
 * sesión. Las reglas finas (dueño de campaña, dueño de homebrew, ADMIN) se validan en
 * los servicios y con @PreAuthorize.
 */
@Configuration
@EnableMethodSecurity
public class SecurityConfig {

    @Bean
    public SecurityFilterChain filterChain(HttpSecurity http,
                                           JwtAuthenticationFilter jwtFilter,
                                           JsonSecurityHandlers handlers,
                                           @org.springframework.beans.factory.annotation.Value("${app.auth.cookie-secure}") boolean cookieSecure)
            throws Exception {
        http.cors(withDefaults());
        // Spring ya manda nosniff, X-Frame-Options DENY, Cache-Control no-store y HSTS (solo en
        // https). La API devuelve JSON, nunca HTML: su CSP no permite cargar nada.
        http.headers(headers -> headers
                .contentSecurityPolicy(csp -> csp.policyDirectives("default-src 'none'; frame-ancestors 'none'"))
                .referrerPolicy(ref -> ref.policy(ReferrerPolicyHeaderWriter.ReferrerPolicy.NO_REFERRER))
                .httpStrictTransportSecurity(hsts -> hsts.includeSubDomains(true).maxAgeInSeconds(31_536_000))
                .addHeaderWriter(new StaticHeadersWriter("Permissions-Policy",
                        "camera=(), microphone=(), geolocation=(), payment=(), usb=()")));
        // XSRF-TOKEN con los mismos atributos que la cookie de sesión. Secure sale de la configuración
        // y no de request.isSecure(): detrás de Caddy y del proxy de Next, el backend recibe HTTP.
        CookieCsrfTokenRepository csrfRepository = CookieCsrfTokenRepository.withHttpOnlyFalse();
        csrfRepository.setCookieCustomizer(cookie -> cookie.secure(cookieSecure).sameSite("Lax"));
        http.csrf(csrf -> csrf
                .csrfTokenRepository(csrfRepository)
                .csrfTokenRequestHandler(new CsrfTokenRequestAttributeHandler())
                // Sin sesión de servidor, cada petición autenticada contaría como un "login" nuevo y
                // Spring rotaría (borraría) el token CSRF en todas las respuestas.
                .sessionAuthenticationStrategy(new NullAuthenticatedSessionStrategy())
                .ignoringRequestMatchers(request -> AuthCookies.readSession(request) == null)
                .ignoringRequestMatchers("/auth/login", "/auth/register"));
        http.addFilterAfter(new CsrfCookieFilter(), BasicAuthenticationFilter.class);
        http.sessionManagement(sm -> sm.sessionCreationPolicy(SessionCreationPolicy.STATELESS));
        http.exceptionHandling(ex -> ex
                .authenticationEntryPoint(handlers.authenticationEntryPoint())
                .accessDeniedHandler(handlers.accessDeniedHandler()));

        http.authorizeHttpRequests(auth -> auth
                // El reparto asíncrono de un stream (SSE) ya fue autorizado en el pedido original.
                .dispatcherTypeMatchers(DispatcherType.ASYNC).permitAll()
                .requestMatchers("/error").permitAll()
                // Chequeo de salud del despliegue: solo responde {"status":"UP"}, sin detalles.
                .requestMatchers(HttpMethod.GET, "/actuator/health", "/actuator/health/**").permitAll()
                .requestMatchers(HttpMethod.OPTIONS, "/**").permitAll()
                .requestMatchers(HttpMethod.POST, "/auth/login", "/auth/register", "/auth/logout").permitAll()
                // Tirar dados sin campaña es público (con límite por IP); no guarda nada si no hay sesión.
                .requestMatchers(HttpMethod.POST, "/api/dice/roll").permitAll()

                // Rutas de lectura que dependen del usuario: requieren sesión aunque sean GET.
                .requestMatchers(HttpMethod.GET,
                        "/api/rules/mine",
                        "/api/feats/mine",
                        "/api/feats/campaigns/**",
                        "/api/magic/spells/mine",
                        "/api/magic/spells/campaigns/**"
                ).authenticated()

                // Contenido de consulta: lectura pública (el homebrew se filtra en los servicios).
                .requestMatchers(HttpMethod.GET,
                        "/api/magic/spells/**",
                        "/api/magic/spell-classes/**",
                        "/api/magic/spell-schools/**",
                        "/api/rules/**",
                        "/api/feats/**"
                ).permitAll()

                .anyRequest().authenticated()
        );
        http.addFilterBefore(jwtFilter, UsernamePasswordAuthenticationFilter.class);

        return http.build();
    }

    @Bean
    PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    AuthenticationProvider authProvider(UserDetailsService uds, PasswordEncoder encoder) {
        DaoAuthenticationProvider provider = new DaoAuthenticationProvider(uds);
        provider.setPasswordEncoder(encoder);
        return provider;
    }

    @Bean
    AuthenticationManager authenticationManager(AuthenticationConfiguration cfg) throws Exception {
        return cfg.getAuthenticationManager();
    }

    @Bean
    public CorsConfigurationSource corsConfigurationSource(
            @Value("${app.cors.allowed-origins}") String allowedOrigins) {
        CorsConfiguration config = new CorsConfiguration();
        config.setAllowedOrigins(Arrays.stream(allowedOrigins.split(","))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .toList());
        config.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        // Idempotency-Key: las operaciones de la tesorería (evita registrar dos veces un reintento).
        config.setAllowedHeaders(List.of("Authorization", "Content-Type", "Accept-Language", "X-XSRF-TOKEN", "Idempotency-Key"));
        config.setAllowCredentials(true);

        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", config);
        return source;
    }
}
