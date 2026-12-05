package ar.utn.tup.goblinmaster.auth;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtParser;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.util.Date;
import java.util.function.Function;

/**
 * Emisión y validación del JWT de sesión (HS256).
 *
 * El parser solo acepta tokens firmados con esta clave: rechaza los que no traen firma
 * ({@code alg: none}), los firmados con otra clave y los vencidos.
 */
@Service
public class JwtService {
    private final SecretKey key;
    private final JwtParser parser;
    private final long expirationMs;

    public JwtService(@Value("${app.jwt.secret}") String secret,
                      @Value("${app.jwt.expiration-ms}") long expirationMs) {
        if (secret == null || secret.isBlank()) {
            throw new IllegalStateException("Falta la propiedad app.jwt.secret");
        }
        // Si el secreto parece Base64, se decodifica; si no, se usan sus bytes en UTF-8.
        byte[] keyBytes;
        try {
            boolean looksBase64 = secret.matches("^[A-Za-z0-9+/=]+$") && secret.length() % 4 == 0;
            keyBytes = looksBase64 ? Decoders.BASE64.decode(secret) : secret.getBytes(StandardCharsets.UTF_8);
        } catch (Exception ex) {
            throw new IllegalStateException("Secreto JWT inválido (no se pudo decodificar)", ex);
        }
        if (keyBytes.length < 32) { // 256 bits
            throw new IllegalStateException("app.jwt.secret es demasiado corto: se requieren al menos 256 bits (32 bytes).");
        }
        this.key = Keys.hmacShaKeyFor(keyBytes);
        this.parser = Jwts.parser().verifyWith(key).build();
        this.expirationMs = expirationMs;
    }

    public String generateToken(UserDetails user) {
        return generateToken(user, null);
    }

    public String generateToken(UserDetails user, String role) {
        return generateToken(user.getUsername(), role, 0);
    }

    /**
     * Token de sesión. {@code tv} es la versión de sesión del usuario al emitirlo: si después
     * cambia (logout, baja), el token deja de valer aunque no haya vencido.
     */
    public String generateToken(String email, String role, int tokenVersion) {
        long now = System.currentTimeMillis();
        var builder = Jwts.builder()
                .subject(email)
                .claim("tv", tokenVersion)
                .issuedAt(new Date(now))
                .expiration(new Date(now + expirationMs));
        if (role != null) builder.claim("role", role);
        // Algoritmo fijo: con signWith(key) solo, jjwt lo elegiría según el largo de la clave.
        return builder.signWith(key, Jwts.SIG.HS256).compact();
    }

    public String extractUsername(String token) {
        return extractClaim(token, Claims::getSubject);
    }

    public boolean isValid(String token, UserDetails user) {
        try {
            return extractUsername(token).equals(user.getUsername());
        } catch (RuntimeException e) {
            return false;
        }
    }

    /** Lanza JwtException si el token no es válido (firma, formato o vencimiento). */
    public <T> T extractClaim(String token, Function<Claims, T> claimsResolver) {
        return claimsResolver.apply(parser.parseSignedClaims(token).getPayload());
    }

    /** Versión de sesión del token (0 si no la trae). Lanza JwtException si el token no es válido. */
    public int extractTokenVersion(String token) {
        Integer tv = extractClaim(token, c -> c.get("tv", Integer.class));
        return tv == null ? 0 : tv;
    }

    public long getExpirationMs() {
        return expirationMs;
    }

    public String extractRole(String token) {
        try {
            return extractClaim(token, c -> c.get("role", String.class));
        } catch (RuntimeException ex) {
            return null;
        }
    }
}
