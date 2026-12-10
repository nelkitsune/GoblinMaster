package ar.utn.tup.goblinmaster.characters.sheet;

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

/** Casos CS de docs/testing.md: ficha, atributos y notas de personajes (V55, Etapa 3 de la reforma). */
class CharacterSheetIT extends AbstractIntegrationTest {

    /** Una mesa: director, dos jugadores y una campaña activa. */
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
        Map<String, Object> body = new HashMap<>(Map.of("name", "PJ " + as.username(), "maxHp", 12, "baseInitiative", 2));
        body.putAll(extra);
        long id = api.read(api.post("/api/characters", as, body).andExpect(status().isCreated())).get("id").asLong();
        api.post("/api/characters/" + id + "/campaigns/" + campaignId, as, null).andExpect(status().isNoContent());
        return id;
    }

    private static String sheet(long campaign, long character) {
        return "/api/campaigns/" + campaign + "/characters/" + character;
    }

    private static List<String> names(JsonNode array, String field) {
        List<String> out = new ArrayList<>();
        array.forEach(n -> out.add(n.get(field).asText()));
        return out;
    }

    @Test
    void CS01_laFichaGuardaLosDatosNuevosYUnJugadorCreaSuPropioPj() throws Exception {
        Table t = table();
        long pj = character(t.p1(), t.id(), Map.of("userId", t.p1().id(), "race", "Elfa", "characterClass", "Maga",
                "level", 5, "affiliation", "Gremio", "location", "Puertoniebla", "description", "Curiosa", "extraInfo", "Zurda"));
        api.get(sheet(t.id(), pj), t.p2()).andExpect(status().isOk())
                .andExpect(jsonPath("$.race").value("Elfa"))
                .andExpect(jsonPath("$.characterClass").value("Maga"))
                .andExpect(jsonPath("$.level").value(5))
                .andExpect(jsonPath("$.location").value("Puertoniebla"))
                .andExpect(jsonPath("$.playerUsername").value(t.p1().username()))
                .andExpect(jsonPath("$.isNpc").value(false))
                .andExpect(jsonPath("$.canEdit").value(false));
        api.get(sheet(t.id(), pj), t.p1()).andExpect(jsonPath("$.canEdit").value(true));
        api.get(sheet(t.id(), pj), t.dm()).andExpect(jsonPath("$.canEdit").value(true)).andExpect(jsonPath("$.viewerIsDm").value(true));

        // Puede tener otro PJ en la misma campaña; el otro jugador no puede editar ninguno.
        long second = character(t.p1(), t.id(), Map.of("userId", t.p1().id()));
        JsonNode list = api.read(api.get("/api/campaigns/" + t.id() + "/characters", t.p2()));
        assertThat(list).hasSize(2);
        api.patch("/api/characters/" + second, t.p2(), Map.of("name", "Robado", "maxHp", 1, "baseInitiative", 0))
                .andExpect(status().isNotFound());
        api.post("/api/characters", t.dm(), Map.of("name", "X", "maxHp", 1, "baseInitiative", 0, "level", 101))
                .andExpect(status().isBadRequest());
    }

    @Test
    void CS02_losPnjEntranOcultosYElDirectorDecideSiLosVenLosJugadores() throws Exception {
        Table t = table();
        long npc = character(t.dm(), t.id(), Map.of("isNpc", true, "name", "Espía"));
        String list = "/api/campaigns/" + t.id() + "/characters";

        assertThat(names(api.read(api.get(list, t.p1())), "characterName")).doesNotContain("Espía");
        api.get(sheet(t.id(), npc), t.p1()).andExpect(status().isNotFound());
        api.get(sheet(t.id(), npc) + "/notes", t.p1()).andExpect(status().isNotFound());
        api.get(list, t.dm()).andExpect(jsonPath("$[0].visibleToPlayers").value(false));

        api.patch(sheet(t.id(), npc) + "/visibility", t.p1(), Map.of("visibleToPlayers", true)).andExpect(status().isForbidden());
        api.patch(sheet(t.id(), npc) + "/visibility", t.dm(), Map.of("visibleToPlayers", true)).andExpect(status().isNoContent());
        assertThat(names(api.read(api.get(list, t.p1())), "characterName")).contains("Espía");
        api.get(sheet(t.id(), npc), t.p1()).andExpect(status().isOk()).andExpect(jsonPath("$.canEdit").value(false));
    }

    @Test
    void CS03_atributosPublicosViajanConElPersonajeYLosSecretosSonDelDirector() throws Exception {
        Table t = table();
        long pj = character(t.p1(), t.id(), Map.of("userId", t.p1().id()));
        String attrs = sheet(t.id(), pj) + "/attributes";

        api.post(attrs, t.p1(), Map.of("name", "CA", "value", " 18 ", "valueType", "NUMBER")).andExpect(status().isCreated())
                .andExpect(jsonPath("$.value").value("18")).andExpect(jsonPath("$.scope").value("CHARACTER"));
        api.post(attrs, t.p1(), Map.of("name", "Valiente", "value", "TRUE", "valueType", "BOOLEAN"))
                .andExpect(jsonPath("$.value").value("true"));
        api.post(attrs, t.p1(), Map.of("name", "X", "value", "mucho", "valueType", "NUMBER")).andExpect(status().isBadRequest());
        api.post(attrs, t.p1(), Map.of("name", "X", "value", "quizás", "valueType", "BOOLEAN")).andExpect(status().isBadRequest());
        // Un jugador no crea secretos; otro jugador no toca atributos ajenos.
        api.post(attrs, t.p1(), Map.of("name", "S", "value", "x", "valueType", "TEXT", "dmOnly", true)).andExpect(status().isForbidden());
        api.post(attrs, t.p2(), Map.of("name", "S", "value", "x", "valueType", "TEXT")).andExpect(status().isForbidden());

        long secret = api.read(api.post(attrs, t.dm(), Map.of("name", "Maldición", "value", "Licantropía", "valueType", "TEXT", "dmOnly", true))
                .andExpect(jsonPath("$.scope").value("CAMPAIGN"))).get("id").asLong();
        assertThat(names(api.read(api.get(sheet(t.id(), pj), t.dm())).get("attributes"), "name"))
                .containsExactly("CA", "Valiente", "Maldición");
        String forPlayer = api.get(sheet(t.id(), pj), t.p1()).andReturn().getResponse().getContentAsString();
        assertThat(forPlayer).contains("CA").doesNotContain("Maldición").doesNotContain("Licantropía");
        api.patch(attrs + "/" + secret, t.p1(), Map.of("name", "a", "value", "b", "valueType", "TEXT", "dmOnly", false))
                .andExpect(status().isNotFound());

        // En otra campaña (otro director) aparecen los públicos, no el secreto.
        TestUser dm2 = api.register();
        JsonNode other = api.createCampaign(dm2);
        api.join(t.p1(), other);
        long otherId = other.get("id").asLong();
        api.post("/api/characters/" + pj + "/campaigns/" + otherId, t.p1(), null).andExpect(status().isNoContent());
        assertThat(names(api.read(api.get(sheet(otherId, pj), dm2)).get("attributes"), "name")).containsExactly("CA", "Valiente");
        api.delete(sheet(otherId, pj) + "/attributes/" + secret, dm2).andExpect(status().isNotFound());
        api.delete(attrs + "/" + secret, t.dm()).andExpect(status().isNoContent());
    }

    @Test
    void CS04_cadaVisibilidadDeNotaLaLeeSoloQuienCorresponde() throws Exception {
        Table t = table();
        long pj = character(t.p1(), t.id(), Map.of("userId", t.p1().id()));
        String notes = sheet(t.id(), pj) + "/notes";
        Map<String, TestUser> authors = new HashMap<>();
        authors.put("DM_PRIVATE", t.dm());
        authors.put("SHARED", t.p2());
        authors.put("PERSONAL", t.p1());
        authors.put("PLAYERS", t.p2());
        authors.put("PLAYER_DM", t.p2()); // un jugador que no es el del PJ
        for (var e : authors.entrySet()) {
            api.post(notes, e.getValue(), Map.of("title", e.getKey(), "content", "texto", "visibility", e.getKey()))
                    .andExpect(status().isCreated());
        }
        api.post(notes, t.dm(), Map.of("title", "PLAYER_DM del director", "content", "x", "visibility", "PLAYER_DM"))
                .andExpect(status().isCreated());

        assertThat(names(api.read(api.get(notes, t.dm())), "title"))
                .containsExactlyInAnyOrder("DM_PRIVATE", "SHARED", "PLAYER_DM", "PLAYER_DM del director");
        // p1 es el jugador del PJ: ve las PLAYER_DM sobre su personaje.
        assertThat(names(api.read(api.get(notes, t.p1())), "title"))
                .containsExactlyInAnyOrder("SHARED", "PERSONAL", "PLAYERS", "PLAYER_DM", "PLAYER_DM del director");
        assertThat(names(api.read(api.get(notes, t.p2())), "title"))
                .containsExactlyInAnyOrder("SHARED", "PLAYERS", "PLAYER_DM");
    }

    @Test
    void CS05_permisosDeEscrituraDeLasNotas() throws Exception {
        Table t = table();
        long pj = character(t.p1(), t.id(), Map.of("userId", t.p1().id()));
        long npc = character(t.dm(), t.id(), Map.of("isNpc", true));
        String notes = sheet(t.id(), pj) + "/notes";

        api.post(notes, t.dm(), Map.of("title", "a", "content", "b", "visibility", "PLAYERS")).andExpect(status().isBadRequest());
        api.post(notes, t.dm(), Map.of("title", "a", "content", "b", "visibility", "PERSONAL")).andExpect(status().isBadRequest());
        api.post(notes, t.p1(), Map.of("title", "a", "content", "b", "visibility", "DM_PRIVATE")).andExpect(status().isBadRequest());
        // Un PNJ no tiene jugador con quien compartir.
        api.post(sheet(t.id(), npc) + "/notes", t.dm(), Map.of("title", "a", "content", "b", "visibility", "PLAYER_DM"))
                .andExpect(status().isBadRequest());
        api.post(notes, t.p1(), Map.of("title", " ", "content", "b", "visibility", "SHARED")).andExpect(status().isBadRequest());

        long shared = api.read(api.post(notes, t.p1(), Map.of("title", "Mía", "content", "b", "visibility", "SHARED"))).get("id").asLong();
        long personal = api.read(api.post(notes, t.p1(), Map.of("title", "Secreta", "content", "b", "visibility", "PERSONAL"))).get("id").asLong();
        api.get(notes, t.p2()).andExpect(jsonPath("$[0].canEdit").value(false)).andExpect(jsonPath("$[0].canDelete").value(false));
        api.patch(notes + "/" + shared, t.p2(), Map.of("title", "x", "content", "y", "visibility", "SHARED")).andExpect(status().isForbidden());
        api.patch(notes + "/" + shared, t.dm(), Map.of("title", "x", "content", "y", "visibility", "SHARED")).andExpect(status().isForbidden());
        api.patch(notes + "/" + shared, t.p1(), Map.of("title", "Editada", "content", "y", "visibility", "PLAYERS"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.visibility").value("PLAYERS"));
        // El director no puede ver ni borrar lo que no lee.
        api.delete(notes + "/" + personal, t.dm()).andExpect(status().isNotFound());
        api.delete(notes + "/" + shared, t.dm()).andExpect(status().isNotFound());
        long shared2 = api.read(api.post(notes, t.p2(), Map.of("title", "Grosera", "content", "b", "visibility", "SHARED"))).get("id").asLong();
        api.delete(notes + "/" + shared2, t.dm()).andExpect(status().isNoContent());
        api.delete(notes + "/" + personal, t.p1()).andExpect(status().isNoContent());
        // Un ajeno a la campaña no entra.
        api.get(notes, api.register()).andExpect(status().isForbidden());
    }

    @Test
    void CS06_conLaCampanaArchivadaSeLeePeroNoSeEscribe() throws Exception {
        Table t = table();
        long pj = character(t.p1(), t.id(), Map.of("userId", t.p1().id()));
        api.post(sheet(t.id(), pj) + "/notes", t.p1(), Map.of("title", "a", "content", "b", "visibility", "SHARED")).andExpect(status().isCreated());
        api.patch("/api/campaigns/" + t.id(), t.dm(), Map.of("active", false)).andExpect(status().isOk());

        api.get(sheet(t.id(), pj), t.p1()).andExpect(status().isOk()).andExpect(jsonPath("$.readOnly").value(true))
                .andExpect(jsonPath("$.canEdit").value(false));
        api.get(sheet(t.id(), pj) + "/notes", t.p1()).andExpect(status().isOk()).andExpect(jsonPath("$[0].canEdit").value(false));
        api.post(sheet(t.id(), pj) + "/notes", t.p1(), Map.of("title", "a", "content", "b", "visibility", "SHARED")).andExpect(status().isConflict());
        api.post(sheet(t.id(), pj) + "/attributes", t.p1(), Map.of("name", "a", "value", "b", "valueType", "TEXT")).andExpect(status().isConflict());
        api.patch(sheet(t.id(), pj) + "/visibility", t.dm(), Map.of("visibleToPlayers", false)).andExpect(status().isConflict());
    }

    @Test
    void CS07_laBajaDeCuentaBorraLasNotasPersonalesYAnonimizaLasDemas() throws Exception {
        Table t = table();
        long pj = character(t.p1(), t.id(), Map.of("userId", t.p1().id()));
        String notes = sheet(t.id(), pj) + "/notes";
        api.post(notes, t.p2(), Map.of("title", "Personal", "content", "b", "visibility", "PERSONAL")).andExpect(status().isCreated());
        api.post(notes, t.p2(), Map.of("title", "Para todos", "content", "b", "visibility", "SHARED")).andExpect(status().isCreated());

        api.perform(MockMvcRequestBuilders.delete("/api/users/me"), t.p2(), Map.of("password", PASSWORD)).andExpect(status().isNoContent());

        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM character_notes WHERE title = 'Personal' AND character_id = ?", Integer.class, pj)).isZero();
        api.get(notes, t.dm()).andExpect(jsonPath("$[0].title").value("Para todos"))
                .andExpect(jsonPath("$[0].authorUserId").doesNotExist())
                .andExpect(jsonPath("$[0].authorUsername").doesNotExist());
    }

    @Test
    void CS08_unJugadorNoSumaPnjNiReasignaSuPj() throws Exception {
        Table t = table();
        long npc = api.read(api.post("/api/characters", t.p1(), Map.of("name", "PNJ trucho", "maxHp", 5, "baseInitiative", 0, "isNpc", true))
                .andExpect(status().isCreated())).get("id").asLong();
        api.post("/api/characters/" + npc + "/campaigns/" + t.id(), t.p1(), null).andExpect(status().isForbidden());

        // El director crea el PJ de p1: p1 edita la ficha pero no lo vuelve PNJ.
        long pj = character(t.dm(), t.id(), Map.of("userId", t.p1().id(), "name", "Torvan"));
        api.patch("/api/characters/" + pj, t.p1(), Map.of("userId", t.p1().id(), "name", "Torvan", "maxHp", 15, "baseInitiative", 1, "race", "Humano"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.race").value("Humano"));
        api.patch("/api/characters/" + pj, t.p1(), Map.of("name", "Torvan", "maxHp", 15, "baseInitiative", 1, "isNpc", true))
                .andExpect(status().isForbidden());
        api.patch("/api/characters/" + pj, t.dm(), Map.of("userId", t.p2().id(), "name", "Torvan", "maxHp", 15, "baseInitiative", 1))
                .andExpect(status().isOk());
    }
}
