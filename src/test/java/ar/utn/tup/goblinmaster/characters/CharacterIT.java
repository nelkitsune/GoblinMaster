package ar.utn.tup.goblinmaster.characters;

import ar.utn.tup.goblinmaster.support.AbstractIntegrationTest;
import ar.utn.tup.goblinmaster.support.TestApi.TestUser;
import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.Map;

import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Casos PE-01..03 de docs/testing.md. */
class CharacterIT extends AbstractIntegrationTest {

    private JsonNode createCharacter(TestUser as, Long userId) throws Exception {
        Map<String, Object> body = new HashMap<>(Map.of("name", "Personaje", "maxHp", 20, "baseInitiative", 2, "isNpc", userId == null));
        if (userId != null) body.put("userId", userId);
        return api.read(api.post("/api/characters", as, body).andExpect(status().is2xxSuccessful()));
    }

    @Test
    void PE01_unAjenoNoLeeEditaNiBorraUnPersonaje() throws Exception {
        TestUser dm = api.register();
        TestUser other = api.register();
        long id = createCharacter(dm, null).get("id").asLong();
        String url = "/api/characters/" + id;
        api.get(url, other).andExpect(status().is4xxClientError());
        api.patch(url, other, Map.of("name", "Robado", "maxHp", 1, "baseInitiative", 0)).andExpect(status().is4xxClientError());
        api.delete(url, other).andExpect(status().is4xxClientError());
        api.get(url, dm).andExpect(status().isOk());
    }

    @Test
    void PE02_noSeAsignaUnPersonajeAQuienNoEsMiembroDeLaCampana() throws Exception {
        TestUser dm = api.register();
        TestUser stranger = api.register();
        TestUser player = api.register();
        JsonNode campaign = api.createCampaign(dm);
        api.join(player, campaign);
        // Un usuario ajeno responde igual que uno inexistente (no se revela si existe).
        api.post("/api/characters", dm, Map.of("name", "Ajeno", "maxHp", 10, "baseInitiative", 0, "isNpc", false, "userId", stranger.id()))
                .andExpect(status().isNotFound());
        api.post("/api/characters", dm, Map.of("name", "Fantasma", "maxHp", 10, "baseInitiative", 0, "isNpc", false, "userId", 999_999_999))
                .andExpect(status().isNotFound());
        api.post("/api/characters", dm, Map.of("name", "Propio", "maxHp", 10, "baseInitiative", 0, "isNpc", false, "userId", player.id()))
                .andExpect(status().isCreated());
    }

    @Test
    void PE03_validacionDePuntosDeGolpeEIniciativa() throws Exception {
        TestUser dm = api.register();
        api.post("/api/characters", dm, Map.of("name", "X", "maxHp", -1, "baseInitiative", 0)).andExpect(status().isBadRequest());
        api.post("/api/characters", dm, Map.of("name", "X", "maxHp", 10, "baseInitiative", 500)).andExpect(status().isBadRequest());
        api.post("/api/characters", dm, Map.of("maxHp", 10, "baseInitiative", 0)).andExpect(status().isBadRequest());
    }

    @Test
    void PE01b_unJugadorNoAgregaPersonajesAUnaCampanaAjena() throws Exception {
        TestUser dm = api.register();
        TestUser other = api.register();
        long campaignId = api.createCampaign(dm).get("id").asLong();
        long charId = createCharacter(other, null).get("id").asLong();
        api.post("/api/characters/" + charId + "/campaigns/" + campaignId, other, null).andExpect(status().is4xxClientError());
    }
}
