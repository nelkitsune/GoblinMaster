package ar.utn.tup.goblinmaster.auth.security;

import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Component;

import java.time.Duration;

/**
 * Cookies de la sesión.
 * <ul>
 *   <li>{@code gm_session}: el JWT. HttpOnly, así que el JavaScript de la página no lo puede leer
 *       (un XSS no puede robar la sesión).</li>
 *   <li>{@code gm_auth}: solo indica que hay sesión ("1"), para que el front sepa si conviene
 *       pedir /auth/me. No contiene nada secreto.</li>
 * </ul>
 * Las dos son SameSite=Lax y, en producción, Secure ({@code app.auth.cookie-secure=true}).
 */
@Component
public class AuthCookies {

    public static final String SESSION = "gm_session";
    public static final String INDICATOR = "gm_auth";

    private final boolean secure;

    public AuthCookies(@Value("${app.auth.cookie-secure:false}") boolean secure) {
        this.secure = secure;
    }

    /** Agrega las cookies de una sesión nueva a la respuesta. */
    public ResponseEntity.BodyBuilder withSession(ResponseEntity.BodyBuilder response, String token, long maxAgeMs) {
        Duration maxAge = Duration.ofMillis(maxAgeMs);
        return response
                .header(HttpHeaders.SET_COOKIE, cookie(SESSION, token, maxAge, true).toString())
                .header(HttpHeaders.SET_COOKIE, cookie(INDICATOR, "1", maxAge, false).toString());
    }

    /** Agrega cookies vencidas, que el navegador borra. */
    public ResponseEntity.BodyBuilder cleared(ResponseEntity.BodyBuilder response) {
        return response
                .header(HttpHeaders.SET_COOKIE, cookie(SESSION, "", Duration.ZERO, true).toString())
                .header(HttpHeaders.SET_COOKIE, cookie(INDICATOR, "", Duration.ZERO, false).toString());
    }

    private ResponseCookie cookie(String name, String value, Duration maxAge, boolean httpOnly) {
        return ResponseCookie.from(name, value)
                .httpOnly(httpOnly)
                .secure(secure)
                .sameSite("Lax")
                .path("/")
                .maxAge(maxAge)
                .build();
    }

    /** JWT de la cookie de sesión, o null. */
    public static String readSession(HttpServletRequest request) {
        Cookie[] cookies = request.getCookies();
        if (cookies == null) return null;
        for (Cookie c : cookies) {
            if (SESSION.equals(c.getName()) && c.getValue() != null && !c.getValue().isBlank()) return c.getValue();
        }
        return null;
    }
}
