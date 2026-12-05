package ar.utn.tup.goblinmaster.support;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.util.Map;
import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Atajos para los tests de integración: usuarios de prueba, peticiones JSON con o sin token. */
public class TestApi {

    public static final String PASSWORD = "Prueba1234!";

    private final MockMvc mvc;
    private final ObjectMapper json;
    private final JdbcTemplate jdbc;

    public TestApi(MockMvc mvc, ObjectMapper json, JdbcTemplate jdbc) {
        this.mvc = mvc;
        this.json = json;
        this.jdbc = jdbc;
    }

    /** Usuario registrado por la API, con su token. */
    public record TestUser(long id, String username, String email, String token, String userCode) {
        public String bearer() {
            return "Bearer " + token;
        }
    }

    public TestUser register() throws Exception {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        String email = "it-" + suffix + "@example.com";
        String username = "it_" + suffix;
        ResultActions result = perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post("/auth/register"), null,
                Map.of("username", username, "email", email, "password", PASSWORD, "acceptTerms", true))
                .andExpect(status().isOk());
        JsonNode body = read(result);
        long id = body.at("/user/id").asLong();
        String code = jdbc.queryForObject("SELECT user_code FROM users WHERE id = ?", String.class, id);
        return new TestUser(id, username, email, sessionToken(result), code);
    }

    public TestUser registerAdmin() throws Exception {
        TestUser u = register();
        jdbc.update("UPDATE users SET role = 'ADMIN' WHERE id = ?", u.id());
        return u;
    }

    public ResultActions get(String url, TestUser as) throws Exception {
        return perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get(url), as, null);
    }

    public ResultActions post(String url, TestUser as, Object body) throws Exception {
        return perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post(url), as, body);
    }

    public ResultActions put(String url, TestUser as, Object body) throws Exception {
        return perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put(url), as, body);
    }

    public ResultActions patch(String url, TestUser as, Object body) throws Exception {
        return perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch(url), as, body);
    }

    public ResultActions delete(String url, TestUser as) throws Exception {
        return perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete(url), as, null);
    }

    public ResultActions perform(MockHttpServletRequestBuilder req, TestUser as, Object body) throws Exception {
        if (as != null) req.header(HttpHeaders.AUTHORIZATION, as.bearer());
        if (body != null) req.contentType(MediaType.APPLICATION_JSON).content(body instanceof String s ? s : json.writeValueAsString(body));
        return mvc.perform(req);
    }

    /** JWT de la cookie gm_session que dejó la respuesta. */
    public static String sessionToken(ResultActions result) {
        jakarta.servlet.http.Cookie c = result.andReturn().getResponse().getCookie("gm_session");
        return c == null ? null : c.getValue();
    }

    public JsonNode read(ResultActions result) throws Exception {
        String content = result.andReturn().getResponse().getContentAsString();
        return content.isBlank() ? json.nullNode() : json.readTree(content);
    }

    /** Campaña nueva del usuario. Devuelve el JSON de la respuesta. */
    public JsonNode createCampaign(TestUser owner) throws Exception {
        return read(post("/api/campaigns", owner, Map.of("name", "Campaña " + UUID.randomUUID().toString().substring(0, 6)))
                .andExpect(status().isCreated()));
    }

    /** El usuario se une a la campaña con su código. */
    public void join(TestUser user, JsonNode campaign) throws Exception {
        post("/api/campaigns/join", user, Map.of("code", campaign.get("joinCode").asText())).andExpect(status().isOk());
    }

    public JdbcTemplate jdbc() {
        return jdbc;
    }
}
