package ar.utn.tup.goblinmaster.auth;

import ar.utn.tup.goblinmaster.support.AbstractIntegrationTest;
import ar.utn.tup.goblinmaster.support.TestApi.TestUser;
import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Value;
import jakarta.servlet.http.Cookie;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.core.userdetails.User;

import java.util.Map;

import static ar.utn.tup.goblinmaster.support.TestApi.PASSWORD;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Casos AU, US y ER de docs/testing.md. */
class AuthIT extends AbstractIntegrationTest {

    @Value("${app.jwt.secret}")
    String secret;

    @Test
    void AU01_registroValidoGuardaLaContrasenaHasheada() throws Exception {
        TestUser u = api.register();
        assertThat(u.token()).isNotBlank();
        String hash = jdbc.queryForObject("SELECT password FROM users WHERE id = ?", String.class, u.id());
        assertThat(hash).startsWith("$2").doesNotContain(PASSWORD);
    }

    @Test
    void AU02_emailDuplicadoAunqueCambienLasMayusculas() throws Exception {
        TestUser u = api.register();
        api.perform(post("/auth/register"), null,
                        Map.of("username", u.username() + "x", "email", u.email().toUpperCase(), "password", PASSWORD, "acceptTerms", true))
                .andExpect(status().isConflict());
    }

    @Test
    void AU03_registroInvalidoDevuelveErroresPorCampo() throws Exception {
        api.perform(post("/auth/register"), null, Map.of("username", "ab", "email", "no-es-email", "password", "debil"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.username").exists())
                .andExpect(jsonPath("$.fieldErrors.email").exists())
                .andExpect(jsonPath("$.fieldErrors.password").exists());
    }

    @Test
    void AU04_loginValido() throws Exception {
        TestUser u = api.register();
        api.perform(post("/auth/login"), null, Map.of("email", u.email(), "password", PASSWORD))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").doesNotExist())
                .andExpect(jsonPath("$.user.email").value(u.email()));
    }

    @Test
    void SE01_laSesionVaEnUnaCookieHttpOnly() throws Exception {
        TestUser u = api.register();
        var response = api.perform(post("/auth/login"), null, Map.of("email", u.email(), "password", PASSWORD))
                .andReturn().getResponse();
        String setCookie = String.join("|", response.getHeaders(HttpHeaders.SET_COOKIE));
        assertThat(setCookie).contains("gm_session=").contains("HttpOnly").contains("SameSite=Lax").contains("Path=/");
        assertThat(setCookie).containsPattern("gm_auth=1;[^|]*SameSite=Lax");
        assertThat(setCookie).doesNotContainPattern("gm_auth=1;[^|]*HttpOnly");
    }

    @Test
    void SE02_conCookieLasEscriturasExigenElTokenCsrf() throws Exception {
        TestUser u = api.register();
        Cookie session = new Cookie("gm_session", u.token());
        String body = json.writeValueAsString(Map.of("username", u.username() + "_c"));

        var me = mvc.perform(get("/auth/me").cookie(session)).andExpect(status().isOk()).andReturn().getResponse();
        // El token CSRF no se rota en cada petición: si no, el front nunca tendría uno vigente.
        assertThat(me.getCookie("XSRF-TOKEN")).isNotNull();
        assertThat(me.getCookie("XSRF-TOKEN").getMaxAge()).isNotZero();
        mvc.perform(patch("/api/users/me").cookie(session).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isForbidden());
        mvc.perform(patch("/api/users/me").cookie(session, new Cookie("XSRF-TOKEN", "abc"))
                        .header("X-XSRF-TOKEN", "otro").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isForbidden());
        mvc.perform(patch("/api/users/me").cookie(session, new Cookie("XSRF-TOKEN", "abc"))
                        .header("X-XSRF-TOKEN", "abc").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk());
    }

    @Test
    void SE03_elLogoutInvalidaLosTokensEmitidos() throws Exception {
        TestUser u = api.register();
        api.get("/auth/me", u).andExpect(status().isOk());
        var logout = api.post("/auth/logout", u, null).andExpect(status().isNoContent()).andReturn().getResponse();
        assertThat(logout.getCookie("gm_session").getMaxAge()).isZero();
        api.get("/auth/me", u).andExpect(status().isUnauthorized());
        // Un login nuevo emite un token con la versión vigente.
        api.perform(post("/auth/login"), null, Map.of("email", u.email(), "password", PASSWORD)).andExpect(status().isOk());
    }

    @Test
    void SE05_variosLoginsFallidosBloqueanLaCuentaUnRato() throws Exception {
        TestUser u = api.register();
        for (int i = 0; i < 5; i++) {
            api.perform(post("/auth/login"), null, Map.of("email", u.email(), "password", "Mala1234!"))
                    .andExpect(status().isUnauthorized());
        }
        // Aunque ahora la contraseña sea correcta, la cuenta queda frenada.
        api.perform(post("/auth/login"), null, Map.of("email", u.email(), "password", PASSWORD))
                .andExpect(status().isTooManyRequests())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.header().exists("Retry-After"));
    }

    @Test
    void SE04_elLogoutSinSesionNoFalla() throws Exception {
        mvc.perform(post("/auth/logout")).andExpect(status().isNoContent());
    }

    @Test
    void AU05_elLoginFallidoNoRevelaSiElEmailExiste() throws Exception {
        TestUser u = api.register();
        TestUser inactive = api.register();
        jdbc.update("UPDATE users SET active = 0 WHERE id = ?", inactive.id());

        String wrongPassword = message(api.perform(post("/auth/login"), null, Map.of("email", u.email(), "password", "Otra1234!"))
                .andExpect(status().isUnauthorized()));
        String unknownEmail = message(api.perform(post("/auth/login"), null, Map.of("email", "nadie-" + u.email(), "password", PASSWORD))
                .andExpect(status().isUnauthorized()));
        String inactiveUser = message(api.perform(post("/auth/login"), null, Map.of("email", inactive.email(), "password", PASSWORD))
                .andExpect(status().isUnauthorized()));

        assertThat(unknownEmail).isEqualTo(wrongPassword).isEqualTo(inactiveUser);
    }

    @Test
    void AU06_tokensInvalidosDevuelven401() throws Exception {
        TestUser u = api.register();
        mvc.perform(get("/auth/me")).andExpect(status().isUnauthorized());
        mvc.perform(get("/auth/me").header(HttpHeaders.AUTHORIZATION, "Bearer no.es.un-jwt")).andExpect(status().isUnauthorized());

        String tampered = u.token().substring(0, u.token().length() - 3) + (u.token().endsWith("AAA") ? "BBB" : "AAA");
        mvc.perform(get("/auth/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + tampered)).andExpect(status().isUnauthorized());

        String expired = new JwtService(secret, -60_000)
                .generateToken(User.withUsername(u.email()).password("x").roles("USER").build(), "USER");
        mvc.perform(get("/auth/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + expired)).andExpect(status().isUnauthorized());

        mvc.perform(get("/auth/me").header(HttpHeaders.AUTHORIZATION, u.bearer())).andExpect(status().isOk());
    }

    @Test
    void AU07_unUsuarioDesactivadoPierdeElAccesoAunqueSuTokenNoHayaVencido() throws Exception {
        TestUser u = api.register();
        jdbc.update("UPDATE users SET active = 0 WHERE id = ?", u.id());
        api.get("/auth/me", u).andExpect(status().isUnauthorized());
    }

    @Test
    void AU14_elRegistroExigeAceptarLosTerminosYGuardaLaConstancia() throws Exception {
        String suffix = java.util.UUID.randomUUID().toString().substring(0, 8);
        Map<String, Object> base = new java.util.HashMap<>(Map.of(
                "username", "terms_" + suffix, "email", "terms-" + suffix + "@example.com", "password", PASSWORD));

        // Sin el campo, o con false: 400 con el error en acceptTerms y sin crear la cuenta.
        api.perform(post("/auth/register"), null, base)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.acceptTerms").exists());
        base.put("acceptTerms", false);
        api.perform(post("/auth/register"), null, base).andExpect(status().isBadRequest());
        assertThat(api.jdbc().queryForObject("SELECT COUNT(*) FROM users WHERE email = ?", Integer.class, base.get("email")))
                .isZero();

        base.put("acceptTerms", true);
        api.perform(post("/auth/register"), null, base).andExpect(status().isOk());
        Map<String, Object> row = api.jdbc().queryForMap(
                "SELECT terms_version, terms_accepted_at FROM users WHERE email = ?", base.get("email"));
        assertThat(row.get("terms_version")).isEqualTo(termsVersion);
        assertThat(row.get("terms_accepted_at")).isNotNull();
    }

    @Value("${app.legal.terms-version}")
    String termsVersion;

    @Test
    void AU09_elLoginNoDistingueMayusculasEnElEmail() throws Exception {
        TestUser u = api.register();
        api.perform(post("/auth/login"), null, Map.of("email", u.email().toUpperCase(), "password", PASSWORD))
                .andExpect(status().isOk());
    }

    @Test
    void US01_cambiarElNombreDeUsuario() throws Exception {
        TestUser u = api.register();
        api.patch("/api/users/me", u, Map.of("username", u.username() + "_n"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.username").value(u.username() + "_n"));
    }

    @Test
    void US02_noSePuedeAutoasignarRolNiCambiarElEmail() throws Exception {
        TestUser u = api.register();
        api.patch("/api/users/me", u, Map.of("username", u.username(), "role", "ADMIN", "email", "otro@example.com", "id", 1));
        assertThat(jdbc.queryForObject("SELECT role FROM users WHERE id = ?", String.class, u.id())).isEqualTo("USER");
        assertThat(jdbc.queryForObject("SELECT email FROM users WHERE id = ?", String.class, u.id())).isEqualTo(u.email());
    }

    @Test
    void US03_idiomaNoSoportado() throws Exception {
        TestUser u = api.register();
        api.patch("/api/users/me/preferences", u, Map.of("locale", "fr")).andExpect(status().isBadRequest());
        api.patch("/api/users/me/preferences", u, Map.of("locale", "en")).andExpect(status().isOk());
    }

    @Test
    void US04_laAdministracionDeUsuariosEsSoloParaAdmin() throws Exception {
        TestUser user = api.register();
        TestUser admin = api.registerAdmin();
        api.get("/api/users", user).andExpect(status().isForbidden());
        api.get("/api/users", admin).andExpect(status().isOk());
        api.delete("/api/users/" + admin.id(), user).andExpect(status().isForbidden());
    }

    @Test
    void US06_unAdminNoSeDesactivaASiMismo() throws Exception {
        TestUser admin = api.registerAdmin();
        api.delete("/api/users/" + admin.id(), admin).andExpect(status().isBadRequest());
        api.get("/auth/me", admin).andExpect(status().isOk());
    }

    @Test
    void ER01_ER05_formatoDeErrorConsistenteYTraducido() throws Exception {
        JsonNode es = api.read(api.perform(post("/auth/register"), null, Map.of("username", "", "email", "x", "password", "x"))
                .andExpect(status().isBadRequest()));
        assertThat(es.has("timestamp") && es.has("status") && es.has("error") && es.has("message") && es.has("path")).isTrue();
        assertThat(es.get("path").asText()).isEqualTo("/auth/register");

        JsonNode en = api.read(api.perform(post("/auth/register").header(HttpHeaders.ACCEPT_LANGUAGE, "en"), null,
                Map.of("username", "", "email", "x", "password", "x")).andExpect(status().isBadRequest()));
        assertThat(en.at("/fieldErrors/email").asText()).isNotEqualTo(es.at("/fieldErrors/email").asText());
    }

    @Test
    void ER02_jsonMalFormadoNoExponeDetallesInternos() throws Exception {
        JsonNode body = api.read(api.perform(post("/auth/login"), null, "{ esto no es json").andExpect(status().isBadRequest()));
        assertThat(body.get("message").asText()).doesNotContain("Jackson", "com.fasterxml", "Exception");
    }

    @Test
    void ER03_tipoDeParametroInvalido() throws Exception {
        TestUser u = api.register();
        api.get("/api/campaigns/abc", u).andExpect(status().isBadRequest());
    }

    private String message(org.springframework.test.web.servlet.ResultActions r) throws Exception {
        return api.read(r).get("message").asText();
    }
}
