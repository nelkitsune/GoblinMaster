package ar.utn.tup.goblinmaster.auth;

import io.jsonwebtoken.ExpiredJwtException;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.security.SignatureException;
import org.junit.jupiter.api.Test;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetails;

import java.nio.charset.StandardCharsets;
import java.util.Base64;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** AU-08: emisión, validación y vencimiento del JWT. */
class JwtServiceTest {

    private static final String SECRET = "secreto-de-prueba-con-mas-de-32-bytes-0123456789";
    private final UserDetails ana = User.withUsername("ana@test.com").password("x").roles("USER").build();
    private final UserDetails beto = User.withUsername("beto@test.com").password("x").roles("USER").build();

    @Test
    void generaUnTokenValidoParaSuUsuario() {
        JwtService jwt = new JwtService(SECRET, 60_000);
        String token = jwt.generateToken(ana, "USER");
        assertThat(jwt.extractUsername(token)).isEqualTo("ana@test.com");
        assertThat(jwt.extractRole(token)).isEqualTo("USER");
        assertThat(jwt.isValid(token, ana)).isTrue();
    }

    @Test
    void elTokenNoValeParaOtroUsuario() {
        JwtService jwt = new JwtService(SECRET, 60_000);
        assertThat(jwt.isValid(jwt.generateToken(ana, "USER"), beto)).isFalse();
    }

    @Test
    void unTokenVencidoSeRechaza() {
        JwtService jwt = new JwtService(SECRET, -1_000);
        String token = jwt.generateToken(ana, "USER");
        assertThat(jwt.isValid(token, ana)).isFalse();
        assertThatThrownBy(() -> jwt.extractUsername(token)).isInstanceOf(ExpiredJwtException.class);
    }

    @Test
    void unTokenFirmadoConOtroSecretoSeRechaza() {
        String ajeno = new JwtService("otro-secreto-distinto-tambien-de-32-bytes-o-mas", 60_000).generateToken(ana, "USER");
        JwtService jwt = new JwtService(SECRET, 60_000);
        assertThatThrownBy(() -> jwt.extractUsername(ajeno)).isInstanceOf(SignatureException.class);
    }

    @Test
    void unTokenSinFirmaSeRechaza() {
        // SE-JWT: alg "none" con el mismo contenido que un token válido.
        Base64.Encoder b64 = Base64.getUrlEncoder().withoutPadding();
        String header = b64.encodeToString("{\"alg\":\"none\"}".getBytes(StandardCharsets.UTF_8));
        String payload = b64.encodeToString("{\"sub\":\"ana@test.com\",\"role\":\"ADMIN\"}".getBytes(StandardCharsets.UTF_8));
        String unsigned = header + "." + payload + ".";
        JwtService jwt = new JwtService(SECRET, 60_000);
        assertThatThrownBy(() -> jwt.extractUsername(unsigned)).isInstanceOf(JwtException.class);
        assertThat(jwt.isValid(unsigned, ana)).isFalse();
        assertThat(jwt.extractRole(unsigned)).isNull();
    }

    @Test
    void unTokenConElContenidoAlteradoSeRechaza() {
        JwtService jwt = new JwtService(SECRET, 60_000);
        String[] parts = jwt.generateToken(ana, "USER").split("\\.");
        String forged = Base64.getUrlEncoder().withoutPadding()
                .encodeToString("{\"sub\":\"ana@test.com\",\"role\":\"ADMIN\",\"tv\":0}".getBytes(StandardCharsets.UTF_8));
        String tampered = parts[0] + "." + forged + "." + parts[2];
        assertThatThrownBy(() -> jwt.extractUsername(tampered)).isInstanceOf(SignatureException.class);
    }

    @Test
    void firmaSiempreConHs256AunqueLaClaveSeaLarga() {
        JwtService jwt = new JwtService("x".repeat(80), 60_000);
        String header = new String(Base64.getUrlDecoder().decode(jwt.generateToken(ana, "USER").split("\\.")[0]),
                StandardCharsets.UTF_8);
        assertThat(header).contains("\"alg\":\"HS256\"");
    }

    @Test
    void unSecretoCortoNoSeAcepta() {
        assertThatThrownBy(() -> new JwtService("corto", 60_000)).isInstanceOf(RuntimeException.class);
    }
}
