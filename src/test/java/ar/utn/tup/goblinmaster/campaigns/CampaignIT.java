package ar.utn.tup.goblinmaster.campaigns;

import ar.utn.tup.goblinmaster.support.AbstractIntegrationTest;
import ar.utn.tup.goblinmaster.support.TestApi.TestUser;
import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Casos CA y PE-04..07 de docs/testing.md. */
class CampaignIT extends AbstractIntegrationTest {

    @Test
    void CA01_elCreadorQuedaComoOwner() throws Exception {
        TestUser owner = api.register();
        JsonNode c = api.createCampaign(owner);
        assertThat(c.get("ownerId").asLong()).isEqualTo(owner.id());
        assertThat(c.get("joinCode").asText()).isNotBlank();
        api.get("/api/campaigns/" + c.get("id") + "/members", owner)
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].role").value("OWNER"));
    }

    @Test
    void CA02_ajenosYAnonimosNoVenLaCampana() throws Exception {
        TestUser owner = api.register();
        TestUser other = api.register();
        long id = api.createCampaign(owner).get("id").asLong();
        api.get("/api/campaigns/" + id, other).andExpect(status().isForbidden());
        api.get("/api/campaigns/" + id, null).andExpect(status().isUnauthorized());
        api.get("/api/campaigns/" + id + "/members", other).andExpect(status().isForbidden());
    }

    @Test
    void CA03_unJugadorNoEditaNiBorraLaCampana() throws Exception {
        TestUser owner = api.register();
        TestUser player = api.register();
        JsonNode c = api.createCampaign(owner);
        api.join(player, c);
        api.patch("/api/campaigns/" + c.get("id"), player, Map.of("name", "Hackeada")).andExpect(status().isForbidden());
        api.delete("/api/campaigns/" + c.get("id"), player).andExpect(status().isForbidden());
    }

    @Test
    void CA04_CA06_unirseConCodigoUnaSolaVez() throws Exception {
        TestUser owner = api.register();
        TestUser player = api.register();
        JsonNode c = api.createCampaign(owner);
        api.post("/api/campaigns/join", player, Map.of("code", c.get("joinCode").asText().toLowerCase()))
                .andExpect(status().isOk());
        api.get("/api/campaigns/" + c.get("id") + "/members", owner).andExpect(jsonPath("$", hasSize(2)));
        api.post("/api/campaigns/join", player, Map.of("code", c.get("joinCode").asText())).andExpect(status().isConflict());
    }

    @Test
    void CA05_codigoInexistenteOCampanaArchivada() throws Exception {
        TestUser owner = api.register();
        TestUser player = api.register();
        JsonNode c = api.createCampaign(owner);
        api.post("/api/campaigns/join", player, Map.of("code", "GM-NOEXISTE")).andExpect(status().isNotFound());
        api.patch("/api/campaigns/" + c.get("id"), owner, Map.of("active", false)).andExpect(status().isOk());
        api.post("/api/campaigns/join", player, Map.of("code", c.get("joinCode").asText())).andExpect(status().isNotFound());
    }

    @Test
    void CA07_unJugadorNoVeLosEmailsDeLosDemas() throws Exception {
        TestUser owner = api.register();
        TestUser player = api.register();
        JsonNode c = api.createCampaign(owner);
        api.join(player, c);
        String body = api.get("/api/campaigns/" + c.get("id") + "/members", player).andReturn().getResponse().getContentAsString();
        assertThat(body).as("hallazgo S5").doesNotContain(owner.email()).contains(player.email());
        String campaign = api.get("/api/campaigns/" + c.get("id"), player).andReturn().getResponse().getContentAsString();
        assertThat(campaign).as("hallazgo S5").doesNotContain(owner.email());
    }

    @Test
    void CA08_elOwnerNoPuedeAgregarAUnUsuarioCualquieraPorSuId() throws Exception {
        TestUser owner = api.register();
        TestUser victim = api.register();
        long id = api.createCampaign(owner).get("id").asLong();
        api.post("/api/campaigns/" + id + "/members", owner, Map.of("userId", victim.id(), "role", "PLAYER"))
                .andExpect(status().isBadRequest());
        api.get("/api/campaigns/" + id + "/members", owner).andExpect(jsonPath("$", hasSize(1)));
    }

    @Test
    void CA08b_elOwnerAgregaAUnJugadorConSuCodigoDeJugador() throws Exception {
        TestUser owner = api.register();
        TestUser player = api.register();
        long id = api.createCampaign(owner).get("id").asLong();
        api.post("/api/campaigns/" + id + "/members", owner, Map.of("userCode", "USR-NOEXISTE")).andExpect(status().isNotFound());
        api.post("/api/campaigns/" + id + "/members", owner, Map.of("userCode", player.userCode().toLowerCase()))
                .andExpect(status().is2xxSuccessful());
        api.get("/api/campaigns/" + id + "/members", owner).andExpect(jsonPath("$", hasSize(2)));
    }

    @Test
    void CA09_transferirLaDireccion() throws Exception {
        TestUser owner = api.register();
        TestUser player = api.register();
        TestUser stranger = api.register();
        JsonNode c = api.createCampaign(owner);
        api.join(player, c);
        long id = c.get("id").asLong();
        api.post("/api/campaigns/" + id + "/transfer-owner?toUserId=" + stranger.id(), owner, null).andExpect(status().isNotFound());
        api.post("/api/campaigns/" + id + "/transfer-owner?toUserId=" + player.id(), owner, null).andExpect(status().isNoContent());
        api.patch("/api/campaigns/" + id, player, Map.of("name", "Ahora dirijo yo")).andExpect(status().isOk());
        api.patch("/api/campaigns/" + id, owner, Map.of("name", "Ya no")).andExpect(status().isForbidden());
    }

    @Test
    void CA10_noSePuedeQuitarAlOwner() throws Exception {
        TestUser owner = api.register();
        long id = api.createCampaign(owner).get("id").asLong();
        api.delete("/api/campaigns/" + id + "/members/" + owner.id(), owner).andExpect(status().isBadRequest());
    }

    @Test
    void CA11_unaCampanaArchivadaEsDeSoloLectura() throws Exception {
        TestUser owner = api.register();
        TestUser player = api.register();
        JsonNode c = api.createCampaign(owner);
        api.join(player, c);
        long id = c.get("id").asLong();
        api.patch("/api/campaigns/" + id, owner, Map.of("active", false)).andExpect(status().isOk());
        api.post("/api/campaigns/" + id + "/xp-logs", owner, Map.of("xpGained", 100, "participantsText", "Todos"))
                .andExpect(status().isConflict());
        api.patch("/api/campaigns/" + id, owner, Map.of("name", "Cambio")).andExpect(status().isConflict());
        api.delete("/api/campaigns/" + id + "/members/" + player.id(), owner).andExpect(status().isConflict());
        long ruleId = api.read(api.post("/api/rules", owner, Map.of("translations", Map.of("es", Map.of("name", "R", "description", "D"))))).get("id").asLong();
        api.post("/api/campaigns/" + id + "/homebrew/rules/" + ruleId, owner, null).andExpect(status().isConflict());
        // Se puede leer y se puede reactivar.
        api.get("/api/campaigns/" + id, player).andExpect(status().isOk());
        api.patch("/api/campaigns/" + id, owner, Map.of("active", true, "name", "De vuelta")).andExpect(status().isOk());
        api.post("/api/campaigns/" + id + "/xp-logs", owner, Map.of("xpGained", 100, "participantsText", "Todos"))
                .andExpect(status().isCreated());
    }

    @Test
    void CA14_unJugadorDejaLaCampanaYElDirectorNoPuede() throws Exception {
        TestUser owner = api.register();
        TestUser player = api.register();
        JsonNode c = api.createCampaign(owner);
        api.join(player, c);
        long id = c.get("id").asLong();
        api.post("/api/campaigns/" + id + "/leave", owner, null).andExpect(status().isBadRequest());
        api.post("/api/campaigns/" + id + "/leave", player, null).andExpect(status().isNoContent());
        api.get("/api/campaigns/" + id, player).andExpect(status().isForbidden());
        api.get("/api/campaigns/" + id + "/members", owner).andExpect(jsonPath("$", hasSize(1)));
    }

    @Test
    void CA15_regenerarElCodigoInvalidaElAnterior() throws Exception {
        TestUser owner = api.register();
        TestUser player = api.register();
        TestUser late = api.register();
        JsonNode c = api.createCampaign(owner);
        long id = c.get("id").asLong();
        api.post("/api/campaigns/" + id + "/join-code", player, null).andExpect(status().isForbidden());
        JsonNode updated = api.read(api.post("/api/campaigns/" + id + "/join-code", owner, null).andExpect(status().isOk()));
        assertThat(updated.get("joinCode").asText()).isNotEqualTo(c.get("joinCode").asText()).startsWith("GM-");
        api.post("/api/campaigns/join", late, Map.of("code", c.get("joinCode").asText())).andExpect(status().isNotFound());
        api.post("/api/campaigns/join", late, Map.of("code", updated.get("joinCode").asText())).andExpect(status().isOk());
    }

    @Test
    void CA12_elListadoSoloTraeLasCampanasPropiasYFiltra() throws Exception {
        TestUser owner = api.register();
        TestUser other = api.register();
        JsonNode mine = api.createCampaign(owner);
        api.createCampaign(other);
        api.get("/api/campaigns?status=all", owner).andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].id").value(mine.get("id").asLong()));
        api.patch("/api/campaigns/" + mine.get("id"), owner, Map.of("active", false));
        api.get("/api/campaigns?status=active", owner).andExpect(jsonPath("$", hasSize(0)));
        api.get("/api/campaigns?status=archived", owner).andExpect(jsonPath("$", hasSize(1)));
        api.get("/api/campaigns?status=all&name=zzz-no-existe", owner).andExpect(jsonPath("$", hasSize(0)));
    }

    @Test
    void CA13_idInexistente() throws Exception {
        TestUser u = api.register();
        api.get("/api/campaigns/999999999", u).andExpect(status().isNotFound());
    }

    @Test
    void PE04_PE05_PE06_registroDeExperiencia() throws Exception {
        TestUser owner = api.register();
        TestUser player = api.register();
        JsonNode c = api.createCampaign(owner);
        api.join(player, c);
        String url = "/api/campaigns/" + c.get("id") + "/xp-logs";
        JsonNode log = api.read(api.post(url, owner, Map.of("xpGained", 600, "participantsText", "Ana, Beto", "createdByUserId", player.id()))
                .andExpect(status().is2xxSuccessful()));
        assertThat(log.get("createdByUserId").asLong()).isEqualTo(owner.id());
        api.post(url, player, Map.of("xpGained", 600, "participantsText", "Ana")).andExpect(status().isForbidden());
        api.post(url, owner, Map.of("xpGained", -5, "participantsText", "Ana")).andExpect(status().isBadRequest());
        api.get(url, player).andExpect(status().isOk()).andExpect(jsonPath("$.content", hasSize(1)));
    }

    @Test
    void PE07_laPaginacionDelRegistroDeXpTieneLimite() throws Exception {
        TestUser owner = api.register();
        long id = api.createCampaign(owner).get("id").asLong();
        JsonNode page = api.read(api.get("/api/campaigns/" + id + "/xp-logs?size=100000", owner));
        assertThat(page.at("/pageable/pageSize").asInt()).isLessThanOrEqualTo(100);
    }
}
