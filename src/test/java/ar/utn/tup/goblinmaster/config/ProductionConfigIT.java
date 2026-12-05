package ar.utn.tup.goblinmaster.config;

import ar.utn.tup.goblinmaster.support.AbstractIntegrationTest;
import ar.utn.tup.goblinmaster.support.TestApi.TestUser;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.test.context.TestPropertySource;

import java.util.Map;

import static ar.utn.tup.goblinmaster.support.TestApi.PASSWORD;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * PR-01..03: lo que la configuración de producción tiene que garantizar.
 * Con cookie-secure=true (como en el perfil prod) todas las cookies, incluida XSRF-TOKEN, llevan
 * Secure aunque la petición llegue por HTTP (detrás del proxy).
 */
@TestPropertySource(properties = "app.auth.cookie-secure=true")
class ProductionConfigIT extends AbstractIntegrationTest {

    @Test
    void PR01_elChequeoDeSaludEsPublicoYNoDaDetalles() throws Exception {
        String body = mvc.perform(get("/actuator/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"))
                .andReturn().getResponse().getContentAsString();
        assertThat(body).doesNotContain("components").doesNotContain("db");
        mvc.perform(get("/actuator/health/liveness")).andExpect(status().isOk());
        mvc.perform(get("/actuator/health/readiness")).andExpect(status().isOk());
    }

    @Test
    void PR02_ningunOtroEndpointDeActuatorEstaExpuesto() throws Exception {
        for (String path : new String[]{"/actuator", "/actuator/env", "/actuator/beans", "/actuator/heapdump"}) {
            mvc.perform(get(path)).andExpect(status().isUnauthorized());
        }
        TestUser u = api.register();
        for (String path : new String[]{"/actuator/env", "/actuator/beans", "/actuator/heapdump"}) {
            assertThat(api.get(path, u).andReturn().getResponse().getStatus()).as(path).isEqualTo(404);
        }
    }

    @Test
    void PR03_conCookieSecureTodasLasCookiesLlevanSecureIncluidoXsrf() throws Exception {
        TestUser u = api.register();
        var login = api.perform(post("/auth/login"), null, Map.of("email", u.email(), "password", PASSWORD))
                .andReturn().getResponse();
        String setCookie = String.join("|", login.getHeaders(HttpHeaders.SET_COOKIE));
        assertThat(setCookie).containsPattern("gm_session=[^|]*Secure").containsPattern("gm_auth=1;[^|]*Secure");

        var me = mvc.perform(get("/auth/me").cookie(new Cookie("gm_session", u.token())))
                .andExpect(status().isOk()).andReturn().getResponse();
        Cookie xsrf = me.getCookie("XSRF-TOKEN");
        assertThat(xsrf).isNotNull();
        assertThat(xsrf.getSecure()).isTrue();
        // SameSite=Lax viaja como atributo de la Cookie y MockMvc no lo serializa: se verifica contra
        // el servidor real (docs/despliegue.md, verificación del compose).
        assertThat(xsrf.getAttribute("SameSite")).isEqualTo("Lax");
    }
}
