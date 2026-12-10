package ar.utn.tup.goblinmaster.campaigns.encounter;

import ar.utn.tup.goblinmaster.support.AbstractIntegrationTest;
import ar.utn.tup.goblinmaster.support.TestApi.TestUser;
import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Casos EN de docs/testing.md: último combate de la campaña (V54, Etapa 2 de la reforma). */
class EncounterIT extends AbstractIntegrationTest {

    private static Map<String, Object> combatant(String name, Object... extra) {
        Map<String, Object> m = new HashMap<>(Map.of("name", name, "kind", "NPC_ENEMY", "hp", 10, "initiativeMod", 2));
        for (int i = 0; i < extra.length; i += 2) m.put((String) extra[i], extra[i + 1]);
        return m;
    }

    private static Map<String, Object> body(Long version, int round, List<Map<String, Object>> combatants) {
        Map<String, Object> m = new HashMap<>();
        m.put("version", version);
        m.put("round", round);
        m.put("combatants", combatants);
        return m;
    }

    private String url(long campaignId) {
        return "/api/campaigns/" + campaignId + "/encounter";
    }

    @Test
    void EN01_elDirectorGuardaYRecuperaElCombate() throws Exception {
        TestUser dm = api.register();
        long id = api.createCampaign(dm).get("id").asLong();
        api.get(url(id), dm).andExpect(status().isNoContent());

        JsonNode saved = api.read(api.put(url(id), dm, body(null, 2, List.of(
                combatant("Goblin jefe", "initiativeRoll", 17, "currentTurn", true),
                combatant("Goblin arquero", "hp", -3, "defeated", true, "kind", "NPC_ALLY", "hpMax", 6))))
                .andExpect(status().isOk()));
        assertThat(saved.get("version").asLong()).isZero();

        api.get(url(id), dm).andExpect(status().isOk())
                .andExpect(jsonPath("$.round").value(2))
                .andExpect(jsonPath("$.combatants", hasSize(2)))
                .andExpect(jsonPath("$.combatants[0].name").value("Goblin jefe"))
                .andExpect(jsonPath("$.combatants[0].currentTurn").value(true))
                .andExpect(jsonPath("$.combatants[0].initiativeRoll").value(17))
                .andExpect(jsonPath("$.combatants[1].hp").value(-3))
                .andExpect(jsonPath("$.combatants[1].defeated").value(true))
                .andExpect(jsonPath("$.combatants[1].kind").value("NPC_ALLY"));
    }

    @Test
    void EN02_jugadoresAjenosYAnonimosNoVenNiTocanElCombate() throws Exception {
        TestUser dm = api.register();
        TestUser player = api.register();
        TestUser other = api.register();
        JsonNode c = api.createCampaign(dm);
        api.join(player, c);
        long id = c.get("id").asLong();
        api.put(url(id), dm, body(null, 1, List.of(combatant("Secreto")))).andExpect(status().isOk());

        for (TestUser u : List.of(player, other)) {
            String res = api.get(url(id), u).andExpect(status().isForbidden()).andReturn().getResponse().getContentAsString();
            assertThat(res).doesNotContain("Secreto");
            api.put(url(id), u, body(0L, 1, List.of())).andExpect(status().isForbidden());
            api.delete(url(id), u).andExpect(status().isForbidden());
        }
        api.get(url(id), null).andExpect(status().isUnauthorized());
        api.get(url(999_999_999), dm).andExpect(status().isNotFound());
        api.get(url(id), dm).andExpect(jsonPath("$.combatants[0].name").value("Secreto"));
    }

    @Test
    void EN03_unaVersionViejaNoPisaLosCambiosDeOtroDispositivo() throws Exception {
        TestUser dm = api.register();
        long id = api.createCampaign(dm).get("id").asLong();
        api.put(url(id), dm, body(null, 1, List.of(combatant("A")))).andExpect(status().isOk());
        api.put(url(id), dm, body(0L, 2, List.of(combatant("B")))).andExpect(jsonPath("$.version").value(1));

        // El otro dispositivo todavía tiene la versión 0, o cree que no había combate.
        api.put(url(id), dm, body(0L, 3, List.of(combatant("Viejo")))).andExpect(status().isConflict());
        api.put(url(id), dm, body(null, 3, List.of(combatant("Viejo")))).andExpect(status().isConflict());
        api.get(url(id), dm).andExpect(jsonPath("$.combatants[0].name").value("B"));
    }

    @Test
    void EN04_empezarDeCeroBorraElCombate() throws Exception {
        TestUser dm = api.register();
        long id = api.createCampaign(dm).get("id").asLong();
        api.put(url(id), dm, body(null, 4, List.of(combatant("A")))).andExpect(status().isOk());
        api.delete(url(id), dm).andExpect(status().isNoContent());
        api.get(url(id), dm).andExpect(status().isNoContent());
        // Una ventana con la versión anterior no lo resucita.
        api.put(url(id), dm, body(0L, 4, List.of(combatant("A")))).andExpect(status().isConflict());
        api.put(url(id), dm, body(null, 1, List.of(combatant("Nuevo")))).andExpect(jsonPath("$.version").value(0));
        Integer rows = jdbc.queryForObject("SELECT COUNT(*) FROM campaign_encounters WHERE campaign_id = ?", Integer.class, id);
        assertThat(rows).isEqualTo(1);
    }

    @Test
    void EN05_conLaCampanaArchivadaSeLeePeroNoSeCambia() throws Exception {
        TestUser dm = api.register();
        long id = api.createCampaign(dm).get("id").asLong();
        api.put(url(id), dm, body(null, 1, List.of(combatant("A")))).andExpect(status().isOk());
        api.patch("/api/campaigns/" + id, dm, Map.of("active", false)).andExpect(status().isOk());
        api.get(url(id), dm).andExpect(status().isOk());
        api.put(url(id), dm, body(0L, 2, List.of())).andExpect(status().isConflict());
        api.delete(url(id), dm).andExpect(status().isConflict());
    }

    @Test
    void EN06_validaciones() throws Exception {
        TestUser dm = api.register();
        TestUser otherDm = api.register();
        long id = api.createCampaign(dm).get("id").asLong();
        api.put(url(id), dm, body(null, 1, List.of(combatant(" ")))).andExpect(status().isBadRequest());
        api.put(url(id), dm, body(null, 0, List.of())).andExpect(status().isBadRequest());
        api.put(url(id), dm, body(null, 1, List.of(combatant("A", "initiativeMod", 500)))).andExpect(status().isBadRequest());
        api.put(url(id), dm, body(null, 1, List.of(combatant("A", "kind", "DRAGON")))).andExpect(status().isBadRequest());
        api.put(url(id), dm, body(null, 1, List.of(combatant("A", "currentTurn", true), combatant("B", "currentTurn", true))))
                .andExpect(status().isBadRequest());
        List<Map<String, Object>> many = new ArrayList<>();
        for (int i = 0; i < 101; i++) many.add(combatant("G" + i));
        api.put(url(id), dm, body(null, 1, many)).andExpect(status().isBadRequest());

        // Un personaje de otra campaña no puede entrar al combate.
        long otherCampaign = api.createCampaign(otherDm).get("id").asLong();
        long foreign = api.read(api.post("/api/characters", otherDm,
                Map.of("name", "Ajeno", "maxHp", 10, "baseInitiative", 0, "isNpc", true))).get("id").asLong();
        api.post("/api/characters/" + foreign + "/campaigns/" + otherCampaign, otherDm, null).andExpect(status().is2xxSuccessful());
        api.put(url(id), dm, body(null, 1, List.of(combatant("Ajeno", "characterId", foreign)))).andExpect(status().isBadRequest());
        api.get(url(id), dm).andExpect(status().isNoContent());
    }

    @Test
    void EN07_unPersonajeDeLaCampanaQuedaVinculado() throws Exception {
        TestUser dm = api.register();
        long id = api.createCampaign(dm).get("id").asLong();
        long character = api.read(api.post("/api/characters", dm,
                Map.of("name", "Torvan", "maxHp", 30, "baseInitiative", 3, "isNpc", true))).get("id").asLong();
        api.post("/api/characters/" + character + "/campaigns/" + id, dm, null).andExpect(status().is2xxSuccessful());
        api.put(url(id), dm, body(null, 1, List.of(combatant("Torvan", "characterId", character, "kind", "PC"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.combatants[0].characterId").value(character));
    }

    @Test
    void EN08_dosGuardadosSimultaneosConLaMismaVersionNoSePisan() throws Exception {
        var dm = api.register();
        long id = api.createCampaign(dm).get("id").asLong();
        long version = api.read(api.put(url(id), dm, body(null, 1, List.of(combatant("Base"))))
                .andExpect(status().isOk())).get("version").asLong();

        // Las dos ventanas parten de la misma versión y guardan a la vez.
        var pool = java.util.concurrent.Executors.newFixedThreadPool(2);
        var start = new java.util.concurrent.CountDownLatch(1);
        List<java.util.concurrent.Future<Integer>> results = new java.util.ArrayList<>();
        for (String name : List.of("Ventana A", "Ventana B")) {
            results.add(pool.submit(() -> {
                start.await();
                return api.put(url(id), dm, body(version, 2, List.of(combatant(name)))).andReturn().getResponse().getStatus();
            }));
        }
        start.countDown();
        List<Integer> statuses = new java.util.ArrayList<>();
        for (var f : results) statuses.add(f.get(30, java.util.concurrent.TimeUnit.SECONDS));
        pool.shutdown();

        org.assertj.core.api.Assertions.assertThat(statuses).containsExactlyInAnyOrder(200, 409);
        var saved = api.read(api.get(url(id), dm));
        org.assertj.core.api.Assertions.assertThat(saved.get("version").asLong()).isEqualTo(version + 1);
        org.assertj.core.api.Assertions.assertThat(saved.get("combatants")).hasSize(1);
    }
}
