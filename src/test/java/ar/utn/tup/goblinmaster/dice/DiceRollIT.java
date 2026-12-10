package ar.utn.tup.goblinmaster.dice;

import ar.utn.tup.goblinmaster.support.AbstractIntegrationTest;
import ar.utn.tup.goblinmaster.support.TestApi.TestUser;
import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static ar.utn.tup.goblinmaster.support.TestApi.PASSWORD;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Casos DR de docs/testing.md: tiradas de dados y tiradas secretas (V56, Etapa 4 de la reforma). */
class DiceRollIT extends AbstractIntegrationTest {

    private record Table(TestUser dm, TestUser p1, TestUser p2, long id) {}

    private Table table() throws Exception {
        TestUser dm = api.register();
        TestUser p1 = api.register();
        TestUser p2 = api.register();
        JsonNode c = api.createCampaign(dm);
        api.join(p1, c);
        api.join(p2, c);
        return new Table(dm, p1, p2, c.get("id").asLong());
    }

    private long character(TestUser as, long campaignId, Map<String, Object> extra) throws Exception {
        Map<String, Object> body = new HashMap<>(Map.of("name", "PJ " + as.username(), "maxHp", 10, "baseInitiative", 1));
        body.putAll(extra);
        long id = api.read(api.post("/api/characters", as, body).andExpect(status().isCreated())).get("id").asLong();
        api.post("/api/characters/" + id + "/campaigns/" + campaignId, as, null).andExpect(status().isNoContent());
        return id;
    }

    private void attribute(TestUser dm, long campaignId, long characterId, String name, String value, boolean dmOnly) throws Exception {
        api.post("/api/campaigns/" + campaignId + "/characters/" + characterId + "/attributes", dm,
                Map.of("name", name, "value", value, "valueType", "NUMBER", "dmOnly", dmOnly)).andExpect(status().isCreated());
    }

    private static String rolls(long campaignId) {
        return "/api/campaigns/" + campaignId + "/rolls";
    }

    private static List<String> labels(JsonNode list) {
        List<String> out = new ArrayList<>();
        list.forEach(n -> out.add(n.get("label").asText()));
        return out;
    }

    @Test
    void DR01_sinSesionSeTiraPeroNoSeGuarda() throws Exception {
        int before = jdbc.queryForObject("SELECT COUNT(*) FROM dice_rolls", Integer.class);
        JsonNode r = api.read(api.post("/api/dice/roll", null, Map.of("formula", "2d6+3", "label", "Prueba",
                "modifiers", List.of(Map.of("label", "suerte", "value", 2)))).andExpect(status().isOk()));
        assertThat(r.get("id").isNull()).isTrue();
        JsonNode res = r.get("results").get(0);
        int dice = res.get("breakdown").get(0).get("rolls").get(0).asInt() + res.get("breakdown").get(0).get("rolls").get(1).asInt();
        assertThat(res.get("total").asInt()).isEqualTo(dice + 3 + 2).isBetween(7, 17);
        assertThat(res.get("formula").asText()).isEqualTo("2d6+3+2");
        assertThat(res.get("breakdown").get(2).get("label").asText()).isEqualTo("suerte");
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM dice_rolls", Integer.class)).isEqualTo(before);
        // Sin sesión no hay historial.
        api.get("/api/dice/rolls", null).andExpect(status().isUnauthorized());
    }

    @Test
    void DR02_formulasInvalidasDan400ConMensaje() throws Exception {
        for (String f : List.of("1d20;DROP TABLE users", "Math.random()", "2**3", "0d6", "1d1", "300d6", "1d20+")) {
            api.post("/api/dice/roll", null, Map.of("formula", f)).andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.message").isNotEmpty());
        }
        api.post("/api/dice/roll", null, Map.of("formula", "1d20x")).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("«x»")));
        api.post("/api/dice/roll", null, Map.of("formula", "1d20", "modifiers", List.of(Map.of("label", "x", "value", 20000))))
                .andExpect(status().isBadRequest());
    }

    @Test
    void DR03_elHistorialGeneralEsDeCadaUsuarioYSePuedeVaciar() throws Exception {
        TestUser a = api.register();
        TestUser b = api.register();
        api.post("/api/dice/roll", a, Map.of("formula", "1d20", "label", "A1")).andExpect(status().isCreated());
        api.post("/api/dice/roll", a, Map.of("formula", "1d8", "label", "A2")).andExpect(status().isCreated());
        api.post("/api/dice/roll", b, Map.of("formula", "1d4", "label", "B1")).andExpect(status().isCreated());

        assertThat(labels(api.read(api.get("/api/dice/rolls", a)))).containsExactly("A2", "A1");
        assertThat(labels(api.read(api.get("/api/dice/rolls", b)))).containsExactly("B1");
        assertThat(labels(api.read(api.get("/api/dice/rolls?limit=1", a)))).containsExactly("A2");
        api.get("/api/dice/rolls?limit=51", a).andExpect(status().isBadRequest());

        api.delete("/api/dice/rolls", a).andExpect(status().isNoContent());
        assertThat(api.read(api.get("/api/dice/rolls", a))).isEmpty();
        assertThat(labels(api.read(api.get("/api/dice/rolls", b)))).containsExactly("B1");
    }

    @Test
    void DR04_unaTiradaPublicaLaVeTodaLaMesa() throws Exception {
        Table t = table();
        long pj = character(t.p1(), t.id(), Map.of("userId", t.p1().id(), "name", "Brena"));
        api.post(rolls(t.id()), t.p1(), Map.of("formula", "1d20+4", "label", "Trepar", "characterId", pj))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.visibility").value("PUBLIC"))
                .andExpect(jsonPath("$.results[0].targetName").value("Brena"));
        for (TestUser u : List.of(t.dm(), t.p1(), t.p2())) {
            JsonNode list = api.read(api.get(rolls(t.id()), u).andExpect(status().isOk()));
            assertThat(labels(list)).containsExactly("Trepar");
            assertThat(list.get(0).get("authorUsername").asText()).isEqualTo(t.p1().username());
        }
    }

    @Test
    void DR05_lasSecretasNoLeLleganAUnJugadorNiEnElJsonCrudo() throws Exception {
        Table t = table();
        long id = api.read(api.post(rolls(t.id()), t.dm(), Map.of("formula", "1d20+7", "label", "Emboscada del espectro",
                "visibility", "SECRET")).andExpect(status().isCreated())).get("id").asLong();
        api.post(rolls(t.id()), t.dm(), Map.of("formula", "1d6", "label", "Clima")).andExpect(status().isCreated());

        String raw = api.get(rolls(t.id()), t.p1()).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat(raw).contains("Clima").doesNotContain("espectro").doesNotContain("1d20+7").doesNotContain("SECRET");
        api.get(rolls(t.id()) + "/" + id, t.p1()).andExpect(status().isNotFound());
        api.get(rolls(t.id()) + "?filter=secret", t.p1()).andExpect(status().isForbidden());
        api.get(rolls(t.id()) + "?filter=mine", t.p1()).andExpect(jsonPath("$").isEmpty());

        assertThat(labels(api.read(api.get(rolls(t.id()), t.dm())))).containsExactly("Clima", "Emboscada del espectro");
        assertThat(labels(api.read(api.get(rolls(t.id()) + "?filter=secret", t.dm())))).containsExactly("Emboscada del espectro");
        api.get(rolls(t.id()) + "/" + id, t.dm()).andExpect(status().isOk()).andExpect(jsonPath("$.visibility").value("SECRET"));
        api.get(rolls(t.id()) + "?filter=otra", t.dm()).andExpect(status().isBadRequest());
    }

    @Test
    void DR06_unJugadorNoTiraSecretasNiConPersonajesAjenos() throws Exception {
        Table t = table();
        long ownPc = character(t.p1(), t.id(), Map.of("userId", t.p1().id()));
        long otherPc = character(t.p2(), t.id(), Map.of("userId", t.p2().id()));
        long npc = character(t.dm(), t.id(), Map.of("isNpc", true, "name", "Informante"));

        api.post(rolls(t.id()), t.p1(), Map.of("formula", "1d20", "visibility", "SECRET")).andExpect(status().isForbidden());
        api.post(rolls(t.id()), t.p1(), Map.of("formula", "1d20", "visibility", "PERSONAL")).andExpect(status().isBadRequest());
        api.post(rolls(t.id()), t.p1(), Map.of("formula", "1d20", "characterId", otherPc)).andExpect(status().isForbidden());
        api.post(rolls(t.id()), t.p1(), Map.of("formula", "1d20", "characterId", npc)).andExpect(status().isForbidden());
        api.post(rolls(t.id()), t.p1(), Map.of("formula", "1d20", "characterId", 999_999)).andExpect(status().isBadRequest());
        api.post(rolls(t.id()) + "/group", t.p1(), Map.of("formula", "1d20", "targets", List.of(Map.of("characterId", ownPc))))
                .andExpect(status().isForbidden());
        api.post(rolls(t.id()), t.p1(), Map.of("formula", "1d20", "characterId", ownPc)).andExpect(status().isCreated());
        api.post(rolls(t.id()), t.p1(), Map.of("formula", "1d20")).andExpect(status().isCreated());
        // El director tira con cualquiera de la campaña.
        api.post(rolls(t.id()), t.dm(), Map.of("formula", "1d20", "characterId", otherPc)).andExpect(status().isCreated());
    }

    @Test
    void DR07_grupalConAtributoYModificadoresPorObjetivo() throws Exception {
        Table t = table();
        long guard = character(t.dm(), t.id(), Map.of("isNpc", true, "name", "Guardia"));
        long scout = character(t.dm(), t.id(), Map.of("isNpc", true, "name", "Exploradora"));
        long noAttr = character(t.dm(), t.id(), Map.of("isNpc", true, "name", "Perro"));
        attribute(t.dm(), t.id(), guard, "Percepción", "3", false);
        attribute(t.dm(), t.id(), scout, "percepción", "8", false);

        JsonNode r = api.read(api.post(rolls(t.id()) + "/group", t.dm(), Map.of(
                "formula", "1d20+10", "label", "Percepción", "attributeName", "Percepción",
                "modifiers", List.of(Map.of("label", "noche", "value", -2)),
                "targets", List.of(
                        Map.of("characterId", guard, "modifiers", List.of(Map.of("label", "distraído", "value", -5), Map.of("label", "mascota atenta", "value", 4))),
                        Map.of("characterId", scout),
                        Map.of("characterId", noAttr),
                        Map.of("name", "Goblin 3")))).andExpect(status().isCreated()));

        assertThat(r.get("kind").asText()).isEqualTo("GROUP");
        JsonNode res = r.get("results");
        assertThat(res).hasSize(4);
        assertThat(res.get(0).get("targetName").asText()).isEqualTo("Guardia");
        assertThat(res.get(0).get("formula").asText()).isEqualTo("1d20+10+3-2-5+4");
        int d20 = res.get(0).get("breakdown").get(0).get("rolls").get(0).asInt();
        assertThat(res.get(0).get("total").asInt()).isEqualTo(d20 + 10 + 3 - 2 - 5 + 4);
        assertThat(res.get(1).get("formula").asText()).isEqualTo("1d20+10+8-2");
        assertThat(res.get(2).get("attributeMissing").asBoolean()).isTrue();
        assertThat(res.get(2).get("formula").asText()).isEqualTo("1d20+10-2");
        assertThat(res.get(3).get("targetName").asText()).isEqualTo("Goblin 3");
        assertThat(res.get(3).get("characterId").isNull()).isTrue();

        api.post(rolls(t.id()) + "/group", t.dm(), Map.of("formula", "1d20", "targets", List.of())).andExpect(status().isBadRequest());
        api.post(rolls(t.id()) + "/group", t.dm(), Map.of("formula", "1d20", "targets", List.of(Map.of("name", " "))))
                .andExpect(status().isBadRequest());
    }

    @Test
    void DR08_unAtributoSecretoSoloCuentaEnUnaTiradaSecreta() throws Exception {
        Table t = table();
        long spy = character(t.dm(), t.id(), Map.of("isNpc", true, "name", "Espía"));
        attribute(t.dm(), t.id(), spy, "Sigilo", "12", true);
        Map<String, Object> body = new HashMap<>(Map.of("formula", "1d20", "attributeName", "Sigilo",
                "targets", List.of(Map.of("characterId", spy))));

        JsonNode pub = api.read(api.post(rolls(t.id()) + "/group", t.dm(), body).andExpect(status().isCreated()));
        assertThat(pub.get("results").get(0).get("attributeMissing").asBoolean()).isTrue();
        assertThat(pub.get("results").get(0).get("formula").asText()).isEqualTo("1d20");

        body.put("visibility", "SECRET");
        JsonNode sec = api.read(api.post(rolls(t.id()) + "/group", t.dm(), body).andExpect(status().isCreated()));
        assertThat(sec.get("results").get(0).get("formula").asText()).isEqualTo("1d20+12");
    }

    @Test
    void DR09_unPnjOcultoSaleAnonimoParaLosJugadores() throws Exception {
        Table t = table();
        long npc = character(t.dm(), t.id(), Map.of("isNpc", true, "name", "Asesino encubierto"));
        api.post(rolls(t.id()), t.dm(), Map.of("formula", "1d20", "label", "Iniciativa", "characterId", npc)).andExpect(status().isCreated());

        String raw = api.get(rolls(t.id()), t.p1()).andReturn().getResponse().getContentAsString();
        assertThat(raw).doesNotContain("Asesino").doesNotContain("\"characterId\":" + npc);
        api.get(rolls(t.id()), t.p1()).andExpect(jsonPath("$[0].results[0].hiddenCharacter").value(true));
        api.get(rolls(t.id()), t.dm()).andExpect(jsonPath("$[0].results[0].targetName").value("Asesino encubierto"));

        api.patch("/api/campaigns/" + t.id() + "/characters/" + npc + "/visibility", t.dm(), Map.of("visibleToPlayers", true))
                .andExpect(status().isNoContent());
        api.get(rolls(t.id()), t.p1()).andExpect(jsonPath("$[0].results[0].targetName").value("Asesino encubierto"));
    }

    @Test
    void DR10_laTiradaEnCombateGuardaLaRonda() throws Exception {
        Table t = table();
        api.post(rolls(t.id()), t.p1(), Map.of("formula", "1d20", "inCombat", true))
                .andExpect(jsonPath("$.encounterRound").doesNotExist());
        jdbc.update("INSERT INTO campaign_encounters (campaign_id, round_number, version, updated_at) VALUES (?, 3, 0, NOW(6))", t.id());
        api.post(rolls(t.id()), t.p1(), Map.of("formula", "1d20", "inCombat", true)).andExpect(jsonPath("$.encounterRound").value(3));
        api.post(rolls(t.id()), t.p1(), Map.of("formula", "1d20")).andExpect(jsonPath("$.encounterRound").doesNotExist());
    }

    @Test
    void DR11_permisosArchivadaAjenoAnonimoYPaginacion() throws Exception {
        Table t = table();
        for (int i = 1; i <= 5; i++) api.post(rolls(t.id()), t.p1(), Map.of("formula", "1d6", "label", "T" + i)).andExpect(status().isCreated());
        JsonNode first = api.read(api.get(rolls(t.id()) + "?limit=2", t.p2()));
        assertThat(labels(first)).containsExactly("T5", "T4");
        long last = first.get(1).get("id").asLong();
        assertThat(labels(api.read(api.get(rolls(t.id()) + "?limit=2&before=" + last, t.p2())))).containsExactly("T3", "T2");

        TestUser outsider = api.register();
        api.get(rolls(t.id()), outsider).andExpect(status().isForbidden());
        api.post(rolls(t.id()), outsider, Map.of("formula", "1d6")).andExpect(status().isForbidden());
        api.get(rolls(t.id()), null).andExpect(status().isUnauthorized());
        api.post(rolls(t.id()), null, Map.of("formula", "1d6")).andExpect(status().isUnauthorized());

        api.patch("/api/campaigns/" + t.id(), t.dm(), Map.of("active", false)).andExpect(status().isOk());
        api.post(rolls(t.id()), t.p1(), Map.of("formula", "1d6")).andExpect(status().isConflict());
        api.post(rolls(t.id()) + "/group", t.dm(), Map.of("formula", "1d6", "targets", List.of(Map.of("name", "x"))))
                .andExpect(status().isConflict());
        api.get(rolls(t.id()), t.p1()).andExpect(status().isOk());
    }

    @Test
    void DR13_laBajaDeCuentaBorraLasGeneralesYConservaLasDeCampana() throws Exception {
        Table t = table();
        api.post("/api/dice/roll", t.p1(), Map.of("formula", "1d20", "label", "Mía")).andExpect(status().isCreated());
        api.post(rolls(t.id()), t.p1(), Map.of("formula", "1d20", "label", "En la mesa")).andExpect(status().isCreated());

        api.perform(MockMvcRequestBuilders.delete("/api/users/me"), t.p1(), Map.of("password", PASSWORD)).andExpect(status().isNoContent());

        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM dice_rolls WHERE label = 'Mía'", Integer.class)).isZero();
        api.get(rolls(t.id()), t.dm()).andExpect(jsonPath("$[0].label").value("En la mesa"))
                .andExpect(jsonPath("$[0].authorId").doesNotExist());
    }
}
