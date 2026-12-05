package ar.utn.tup.goblinmaster.config;

import ar.utn.tup.goblinmaster.support.AbstractIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Casos SH de docs/testing.md: cabeceras de seguridad y CORS.
 *
 * MockMvc atiende en http://localhost:80. Un Origin http://localhost:3000 reproduce lo que pasa
 * detrás del proxy de Next: el navegador manda el Origin del front y el backend lo ve como una
 * petición de otro origen, así que CORS_ALLOWED_ORIGINS tiene que incluir el origen público del front.
 */
class SecurityHeadersIT extends AbstractIntegrationTest {

    private static final String FRONT = "http://localhost:3000";
    private static final String EVIL = "https://evil.example";
    private static final String BAD_LOGIN = "{\"email\":\"nadie@example.com\",\"password\":\"Incorrecta1!\"}";

    @Test
    void SH03_lasRespuestasLlevanLasCabecerasDeSeguridad() throws Exception {
        mvc.perform(get("/api/rules"))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Security-Policy", "default-src 'none'; frame-ancestors 'none'"))
                .andExpect(header().string("X-Content-Type-Options", "nosniff"))
                .andExpect(header().string("X-Frame-Options", "DENY"))
                .andExpect(header().string("Referrer-Policy", "no-referrer"))
                .andExpect(header().string("Permissions-Policy", "camera=(), microphone=(), geolocation=(), payment=(), usb=()"))
                .andExpect(header().string(HttpHeaders.CACHE_CONTROL, org.hamcrest.Matchers.containsString("no-store")));
    }

    @Test
    void SH04_hstsSoloPorHttps() throws Exception {
        mvc.perform(get("/api/rules"))
                .andExpect(header().doesNotExist("Strict-Transport-Security"));
        mvc.perform(get("/api/rules").secure(true))
                .andExpect(header().string("Strict-Transport-Security", "max-age=31536000 ; includeSubDomains"));
    }

    @Test
    void SH05_unaEscrituraDesdeOtroOrigenSeRechaza() throws Exception {
        mvc.perform(post("/auth/login").header(HttpHeaders.ORIGIN, EVIL)
                        .contentType(MediaType.APPLICATION_JSON).content(BAD_LOGIN))
                .andExpect(status().isForbidden());
        // Desde el origen del front llega al controlador (credenciales malas: 401, no 403).
        mvc.perform(post("/auth/login").header(HttpHeaders.ORIGIN, FRONT)
                        .contentType(MediaType.APPLICATION_JSON).content(BAD_LOGIN))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void SH06_preflightSoloParaElOrigenPermitido() throws Exception {
        mvc.perform(options("/api/users/me").header(HttpHeaders.ORIGIN, EVIL)
                        .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "PATCH"))
                .andExpect(status().isForbidden())
                .andExpect(header().doesNotExist(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN));
        mvc.perform(options("/api/users/me").header(HttpHeaders.ORIGIN, FRONT)
                        .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "PATCH")
                        .header(HttpHeaders.ACCESS_CONTROL_REQUEST_HEADERS, "content-type,x-xsrf-token"))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN, FRONT))
                .andExpect(header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_CREDENTIALS, "true"));
    }
}
