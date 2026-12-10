package ar.utn.tup.goblinmaster.campaigns;

import ar.utn.tup.goblinmaster.support.AbstractIntegrationTest;
import ar.utn.tup.goblinmaster.support.TestApi.TestUser;
import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;

import java.sql.Timestamp;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Casos RC de docs/testing.md: "últimas campañas usadas" (V53, Etapa 1 de la reforma). */
class CampaignRecentIT extends AbstractIntegrationTest {

    private void open(long id, TestUser as) throws Exception {
        api.post("/api/campaigns/" + id + "/opened", as, null).andExpect(status().isNoContent());
        Thread.sleep(5); // que dos aperturas seguidas no compartan la marca de tiempo
    }

    @Test
    void RC01_lasCampanasAbiertasVuelvenDeLaMasRecienteALaMasVieja() throws Exception {
        TestUser owner = api.register();
        long a = api.createCampaign(owner).get("id").asLong();
        long b = api.createCampaign(owner).get("id").asLong();
        long never = api.createCampaign(owner).get("id").asLong();

        api.get("/api/campaigns/recent", owner).andExpect(status().isOk()).andExpect(jsonPath("$", hasSize(0)));

        open(a, owner);
        open(b, owner);
        open(a, owner);

        api.get("/api/campaigns/recent", owner)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(2)))
                .andExpect(jsonPath("$[0].id").value(a))
                .andExpect(jsonPath("$[1].id").value(b))
                .andExpect(jsonPath("$[0].lastOpenedAt").isNotEmpty())
                .andExpect(jsonPath("$[0].membersCount").value(1));
        api.get("/api/campaigns/recent?limit=1", owner).andExpect(jsonPath("$", hasSize(1)));
        assertThat(never).isPositive();
    }

    @Test
    void RC02_unAjenoNoPuedeMarcarLaCampanaYUnAnonimoTampoco() throws Exception {
        TestUser owner = api.register();
        TestUser other = api.register();
        long id = api.createCampaign(owner).get("id").asLong();

        api.post("/api/campaigns/" + id + "/opened", other, null).andExpect(status().isForbidden());
        api.post("/api/campaigns/" + id + "/opened", null, null).andExpect(status().isUnauthorized());
        api.get("/api/campaigns/recent", null).andExpect(status().isUnauthorized());
        api.post("/api/campaigns/999999999/opened", owner, null).andExpect(status().isNotFound());

        Integer written = jdbc.queryForObject(
                "SELECT COUNT(*) FROM campaign_members WHERE campaign_id = ? AND last_opened_at IS NOT NULL", Integer.class, id);
        assertThat(written).isZero();
    }

    @Test
    void RC03_cadaUsuarioVeSoloSusAperturas() throws Exception {
        TestUser owner = api.register();
        TestUser player = api.register();
        JsonNode c = api.createCampaign(owner);
        api.join(player, c);
        long id = c.get("id").asLong();

        open(id, owner);
        api.get("/api/campaigns/recent", player).andExpect(jsonPath("$", hasSize(0)));
        open(id, player);
        api.get("/api/campaigns/recent", player).andExpect(jsonPath("$", hasSize(1))).andExpect(jsonPath("$[0].id").value(id));
    }

    @Test
    void RC04_limiteFueraDeRango() throws Exception {
        TestUser owner = api.register();
        api.get("/api/campaigns/recent?limit=0", owner).andExpect(status().isBadRequest());
        api.get("/api/campaigns/recent?limit=21", owner).andExpect(status().isBadRequest());
        api.get("/api/campaigns/recent?limit=20", owner).andExpect(status().isOk());
    }

    @Test
    void RC05_alDejarLaCampanaDesapareceDeRecientes() throws Exception {
        TestUser owner = api.register();
        TestUser player = api.register();
        JsonNode c = api.createCampaign(owner);
        api.join(player, c);
        long id = c.get("id").asLong();

        open(id, player);
        api.post("/api/campaigns/" + id + "/leave", player, null).andExpect(status().isNoContent());
        api.get("/api/campaigns/recent", player).andExpect(jsonPath("$", hasSize(0)));
    }

    @Test
    void RC06_abrirNoCambiaLaCampanaYValeConArchivadas() throws Exception {
        TestUser owner = api.register();
        long id = api.createCampaign(owner).get("id").asLong();
        api.patch("/api/campaigns/" + id, owner, Map.of("active", false)).andExpect(status().isOk());
        Timestamp before = jdbc.queryForObject("SELECT updated_at FROM campaigns WHERE id = ?", Timestamp.class, id);

        Thread.sleep(20);
        open(id, owner);

        Timestamp after = jdbc.queryForObject("SELECT updated_at FROM campaigns WHERE id = ?", Timestamp.class, id);
        assertThat(after).isEqualTo(before);
        api.get("/api/campaigns/recent", owner)
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].active").value(false));
    }
}
