package ar.utn.tup.goblinmaster.security;

import ar.utn.tup.goblinmaster.support.AbstractIntegrationTest;
import ar.utn.tup.goblinmaster.support.TestApi.TestUser;
import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Casos PM de docs/testing.md: la matriz de permisos de la Etapa 5 de la reforma (punto 5.4).
 * Todo se verifica contra la API: lo que la interfaz oculte no cuenta como protección.
 */
class PermissionMatrixIT extends AbstractIntegrationTest {

    private record Table(TestUser dm, TestUser p1, TestUser p2, long id, JsonNode campaign) {}

    private Table table() throws Exception {
        TestUser dm = api.register();
        TestUser p1 = api.register();
        TestUser p2 = api.register();
        JsonNode c = api.createCampaign(dm);
        api.join(p1, c);
        api.join(p2, c);
        return new Table(dm, p1, p2, c.get("id").asLong(), c);
    }

    private long character(TestUser as, long campaignId, Map<String, Object> extra) throws Exception {
        Map<String, Object> body = new HashMap<>(Map.of("name", "PJ " + as.username(), "maxHp", 10, "baseInitiative", 1));
        body.putAll(extra);
        long id = api.read(api.post("/api/characters", as, body).andExpect(status().isCreated())).get("id").asLong();
        if (campaignId > 0) api.post("/api/characters/" + id + "/campaigns/" + campaignId, as, null).andExpect(status().isNoContent());
        return id;
    }

    private static String sheet(long campaignId, long characterId) {
        return "/api/campaigns/" + campaignId + "/characters/" + characterId;
    }

    private long note(TestUser as, long campaignId, long characterId, String visibility, String title) throws Exception {
        return api.read(api.post(sheet(campaignId, characterId) + "/notes", as,
                Map.of("title", title, "content", "contenido de " + title, "visibility", visibility))
                .andExpect(status().isCreated())).get("id").asLong();
    }

    private long attribute(TestUser as, long campaignId, long characterId, String name, boolean dmOnly) throws Exception {
        return api.read(api.post(sheet(campaignId, characterId) + "/attributes", as,
                Map.of("name", name, "value", "7", "valueType", "NUMBER", "dmOnly", dmOnly))
                .andExpect(status().isCreated())).get("id").asLong();
    }

    private static List<String> titles(JsonNode list) {
        List<String> out = new ArrayList<>();
        list.forEach(n -> out.add(n.get("title").asText()));
        return out;
    }

    private int statusOf(String method, String url, TestUser as, Object body) throws Exception {
        var req = switch (method) {
            case "GET" -> MockMvcRequestBuilders.get(url);
            case "POST" -> MockMvcRequestBuilders.post(url);
            case "PUT" -> MockMvcRequestBuilders.put(url);
            case "PATCH" -> MockMvcRequestBuilders.patch(url);
            case "DELETE" -> MockMvcRequestBuilders.delete(url);
            default -> throw new IllegalArgumentException(method);
        };
        return api.perform(req, as, body).andReturn().getResponse().getStatus();
    }

    @Test
    void PM01_unJugadorNoLeeNiTocaLasNotasPrivadasDelDirectorNiLasDeOtroJugadorConElDirector() throws Exception {
        Table t = table();
        long pj2 = character(t.p2(), t.id(), Map.of("userId", t.p2().id()));
        long dmNote = note(t.dm(), t.id(), pj2, "DM_PRIVATE", "Secreto del director");
        note(t.p2(), t.id(), pj2, "PLAYER_DM", "Solo con el director");
        note(t.dm(), t.id(), pj2, "SHARED", "Para todos");

        String raw = api.get(sheet(t.id(), pj2) + "/notes", t.p1()).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat(raw).contains("Para todos").doesNotContain("Secreto del director").doesNotContain("Solo con el director");
        assertThat(titles(api.read(api.get(sheet(t.id(), pj2) + "/notes", t.dm()))))
                .contains("Secreto del director", "Solo con el director");

        assertThat(statusOf("PATCH", sheet(t.id(), pj2) + "/notes/" + dmNote, t.p1(), Map.of("title", "x", "content", "y", "visibility", "SHARED")))
                .isIn(403, 404);
        assertThat(statusOf("DELETE", sheet(t.id(), pj2) + "/notes/" + dmNote, t.p1(), null)).isIn(403, 404);
        assertThat(statusOf("DELETE", sheet(t.id(), pj2) + "/notes/" + dmNote, t.p2(), null)).isIn(403, 404);
        assertThat(titles(api.read(api.get(sheet(t.id(), pj2) + "/notes", t.dm())))).contains("Secreto del director");
    }

    @Test
    void PM02_unJugadorNoConsultaTiradasSecretas() throws Exception {
        Table t = table();
        long roll = api.read(api.post("/api/campaigns/" + t.id() + "/rolls", t.dm(),
                Map.of("formula", "1d20+3", "label", "Trampa oculta", "visibility", "SECRET"))).get("id").asLong();
        String raw = api.get("/api/campaigns/" + t.id() + "/rolls", t.p1()).andReturn().getResponse().getContentAsString();
        assertThat(raw).doesNotContain("Trampa oculta");
        api.get("/api/campaigns/" + t.id() + "/rolls/" + roll, t.p1()).andExpect(status().isNotFound());
        api.get("/api/campaigns/" + t.id() + "/rolls?filter=secret", t.p1()).andExpect(status().isForbidden());
        api.get("/api/campaigns/" + t.id() + "/rolls?filter=mine", t.p1()).andExpect(jsonPath("$").isEmpty());
    }

    @Test
    void PM03_unJugadorNoModificaPersonajesAjenos() throws Exception {
        Table t = table();
        long pj2 = character(t.p2(), t.id(), Map.of("userId", t.p2().id(), "name", "Ajeno"));
        long npc = character(t.dm(), t.id(), Map.of("isNpc", true, "name", "Villano"));
        api.patch(sheet(t.id(), npc) + "/visibility", t.dm(), Map.of("visibleToPlayers", true)).andExpect(status().isNoContent());
        long attr = attribute(t.p2(), t.id(), pj2, "Fuerza", false);

        Map<String, Object> edit = Map.of("name", "Robado", "maxHp", 1, "baseInitiative", 0, "userId", t.p1().id());
        for (long target : List.of(pj2, npc)) {
            api.get("/api/characters/" + target, t.p1()).andExpect(status().isNotFound());
            api.patch("/api/characters/" + target, t.p1(), edit).andExpect(status().isNotFound());
            api.delete("/api/characters/" + target, t.p1()).andExpect(status().isNotFound());
            MockMultipartFile file = new MockMultipartFile("file", "a.png", "image/png", new byte[]{(byte) 0x89, 'P', 'N', 'G'});
            assertThat(api.perform(MockMvcRequestBuilders.multipart("/api/characters/" + target + "/image").file(file), t.p1(), null)
                    .andReturn().getResponse().getStatus()).isEqualTo(404);
            assertThat(statusOf("POST", sheet(t.id(), target) + "/attributes", t.p1(),
                    Map.of("name", "Hackeo", "value", "1", "valueType", "NUMBER", "dmOnly", false))).isEqualTo(403);
        }
        assertThat(statusOf("PATCH", sheet(t.id(), pj2) + "/attributes/" + attr, t.p1(),
                Map.of("name", "Fuerza", "value", "1", "valueType", "NUMBER", "dmOnly", false))).isEqualTo(403);
        assertThat(statusOf("DELETE", sheet(t.id(), pj2) + "/attributes/" + attr, t.p1(), null)).isEqualTo(403);
        assertThat(statusOf("PATCH", sheet(t.id(), npc) + "/visibility", t.p1(), Map.of("visibleToPlayers", false))).isEqualTo(403);
        api.get("/api/characters/" + pj2, t.p2()).andExpect(jsonPath("$.name").value("Ajeno"));
    }

    @Test
    void PM04_unUsuarioAjenoNoAccedeANingunDatoDeLaCampana() throws Exception {
        Table t = table();
        long pj = character(t.p1(), t.id(), Map.of("userId", t.p1().id()));
        long noteId = note(t.dm(), t.id(), pj, "SHARED", "Nota");
        long attrId = attribute(t.dm(), t.id(), pj, "Carisma", false);
        long roll = api.read(api.post("/api/campaigns/" + t.id() + "/rolls", t.dm(), Map.of("formula", "1d6"))).get("id").asLong();
        TestUser outsider = api.register();
        String c = "/api/campaigns/" + t.id();
        String s = sheet(t.id(), pj);
        Object[][] calls = {
                {"GET", c, null}, {"PATCH", c, Map.of("name", "Nombre robado")}, {"DELETE", c, null},
                {"GET", c + "/members", null}, {"POST", c + "/members", Map.of("userCode", t.p1().userCode())},
                {"DELETE", c + "/members/" + t.p1().id(), null}, {"POST", c + "/leave", null}, {"POST", c + "/opened", null},
                {"POST", c + "/join-code", null}, {"POST", c + "/transfer-owner?toUserId=" + outsider.id(), null},
                {"GET", c + "/characters", null}, {"DELETE", c + "/characters/" + pj, null},
                {"GET", s, null}, {"PATCH", s + "/visibility", Map.of("visibleToPlayers", true)},
                {"POST", s + "/attributes", Map.of("name", "x", "value", "1", "valueType", "NUMBER", "dmOnly", false)},
                {"PATCH", s + "/attributes/" + attrId, Map.of("name", "x", "value", "1", "valueType", "NUMBER", "dmOnly", false)},
                {"DELETE", s + "/attributes/" + attrId, null},
                {"GET", s + "/notes", null}, {"POST", s + "/notes", Map.of("title", "x", "content", "y", "visibility", "SHARED")},
                {"PATCH", s + "/notes/" + noteId, Map.of("title", "x", "content", "y", "visibility", "SHARED")},
                {"DELETE", s + "/notes/" + noteId, null},
                {"GET", c + "/encounter", null}, {"PUT", c + "/encounter", Map.of("round", 1, "combatants", List.of())},
                {"DELETE", c + "/encounter", null},
                {"GET", c + "/xp-logs", null}, {"GET", c + "/xp-logs/by-participant/" + t.p1().id(), null},
                {"POST", c + "/xp-logs", Map.of("xpGained", 10, "participantsText", "todos")},
                {"GET", c + "/homebrew", null},
                {"GET", c + "/rolls", null}, {"GET", c + "/rolls/" + roll, null},
                {"POST", c + "/rolls", Map.of("formula", "1d6")},
                {"POST", c + "/rolls/group", Map.of("formula", "1d6", "targets", List.of(Map.of("name", "x")))},
                {"POST", "/api/characters/" + pj + "/campaigns/" + t.id(), null},
        };
        List<String> wrong = new ArrayList<>();
        for (Object[] call : calls) {
            int st = statusOf((String) call[0], (String) call[1], outsider, call[2]);
            if (st != 403 && st != 404) wrong.add(call[0] + " " + call[1] + " → " + st);
        }
        assertThat(wrong).as("endpoints que no rechazan al ajeno").isEmpty();
        // Nada cambió: el director sigue viendo todo igual.
        api.get(c, t.dm()).andExpect(status().isOk()).andExpect(jsonPath("$.membersCount").value(3));
        api.get(s + "/notes", t.dm()).andExpect(jsonPath("$.length()").value(1));
    }

    @Test
    void PM05_unDirectorNoAccedeACampanasAjenasYSoloEditaPersonajesDesdeUnaCampanaActiva() throws Exception {
        Table a = table();
        TestUser dmB = api.register();
        TestUser pB = api.register();
        JsonNode b = api.createCampaign(dmB);
        api.join(pB, b);
        long bId = b.get("id").asLong();
        long pjOnlyB = character(pB, bId, Map.of("userId", pB.id(), "name", "Solo en B"));

        api.get("/api/campaigns/" + bId, a.dm()).andExpect(status().isForbidden());
        api.get("/api/campaigns/" + bId + "/characters", a.dm()).andExpect(status().isForbidden());
        api.get(sheet(bId, pjOnlyB), a.dm()).andExpect(status().isForbidden());
        api.get("/api/characters/" + pjOnlyB, a.dm()).andExpect(status().isNotFound());
        api.patch("/api/characters/" + pjOnlyB, a.dm(), Map.of("name", "x", "maxHp", 1, "baseInitiative", 0, "userId", pB.id()))
                .andExpect(status().isNotFound());

        // PJ de p1 en la campaña A (activa): el director lo edita, pero no lo da de baja entero.
        long pj = character(a.p1(), a.id(), Map.of("userId", a.p1().id(), "name", "Compartido"));
        Map<String, Object> edit = Map.of("name", "Compartido (editado)", "maxHp", 12, "baseInitiative", 2, "userId", a.p1().id());
        api.patch("/api/characters/" + pj, a.dm(), edit).andExpect(status().isOk());
        api.delete("/api/characters/" + pj, a.dm()).andExpect(status().isForbidden());

        // Con la campaña archivada el director lo puede leer, pero ya no editar.
        api.patch("/api/campaigns/" + a.id(), a.dm(), Map.of("active", false)).andExpect(status().isOk());
        api.get("/api/characters/" + pj, a.dm()).andExpect(status().isOk());
        api.patch("/api/characters/" + pj, a.dm(), edit).andExpect(status().isNotFound());
        api.post(sheet(a.id(), pj) + "/attributes", a.dm(), Map.of("name", "x", "value", "1", "valueType", "NUMBER", "dmOnly", false))
                .andExpect(status().isConflict());

        // Su jugador sí lo edita y lo da de baja.
        api.patch("/api/characters/" + pj, a.p1(), edit).andExpect(status().isOk());
        api.delete("/api/characters/" + pj, a.p1()).andExpect(status().isNoContent());
    }

    @Test
    void PM06_unAdminNoTieneAccesoACampanasDeLasQueNoEsMiembro() throws Exception {
        Table t = table();
        TestUser admin = api.registerAdmin();
        api.get("/api/campaigns/" + t.id(), admin).andExpect(status().isForbidden());
        api.get("/api/campaigns/" + t.id() + "/rolls", admin).andExpect(status().isForbidden());
        api.get("/api/campaigns/" + t.id() + "/members", admin).andExpect(status().isForbidden());
    }

    @Test
    void PM07_losParametrosDeUrlNoCruzanDatosEntreCampanas() throws Exception {
        TestUser dm = api.register();
        TestUser p1 = api.register();
        JsonNode a = api.createCampaign(dm);
        JsonNode b = api.createCampaign(dm);
        api.join(p1, a);
        api.join(p1, b);
        long aId = a.get("id").asLong(), bId = b.get("id").asLong();
        long pj = character(p1, aId, Map.of("userId", p1.id()));
        api.post("/api/characters/" + pj + "/campaigns/" + bId, p1, null).andExpect(status().isNoContent());
        long onlyA = character(dm, aId, Map.of("isNpc", true, "name", "Solo en A"));

        long noteA = note(dm, aId, pj, "SHARED", "Nota de A");
        long secretAttrA = attribute(dm, aId, pj, "Secreto de A", true);
        long rollA = api.read(api.post("/api/campaigns/" + aId + "/rolls", dm, Map.of("formula", "1d6"))).get("id").asLong();

        // Mismo personaje (está en las dos), pero la nota y el atributo secreto son de A.
        assertThat(titles(api.read(api.get(sheet(bId, pj) + "/notes", dm)))).doesNotContain("Nota de A");
        api.patch(sheet(bId, pj) + "/notes/" + noteA, dm, Map.of("title", "x", "content", "y", "visibility", "SHARED")).andExpect(status().isNotFound());
        api.delete(sheet(bId, pj) + "/notes/" + noteA, dm).andExpect(status().isNotFound());
        api.patch(sheet(bId, pj) + "/attributes/" + secretAttrA, dm, Map.of("name", "x", "value", "1", "valueType", "NUMBER", "dmOnly", true))
                .andExpect(status().isNotFound());
        assertThat(api.get(sheet(bId, pj), dm).andReturn().getResponse().getContentAsString()).doesNotContain("Secreto de A");
        api.get("/api/campaigns/" + bId + "/rolls/" + rollA, dm).andExpect(status().isNotFound());
        // Un personaje que no está en la campaña de la URL.
        api.get(sheet(bId, onlyA), dm).andExpect(status().isNotFound());
        api.post("/api/campaigns/" + bId + "/rolls", dm, Map.of("formula", "1d6", "characterId", onlyA)).andExpect(status().isBadRequest());
        api.post("/api/campaigns/" + bId + "/rolls/group", dm, Map.of("formula", "1d6", "targets", List.of(Map.of("characterId", onlyA))))
                .andExpect(status().isBadRequest());
        // Ids inventados.
        api.get(sheet(aId, 9_999_999), dm).andExpect(status().isNotFound());
        api.get("/api/campaigns/9999999", dm).andExpect(status().isNotFound());
    }

    @Test
    void PM08_elCodigoDeInvitacionSoloLoRecibeElDirectorYUnaArchivadaNoSeTransfiere() throws Exception {
        Table t = table();
        api.post("/api/campaigns/" + t.id() + "/opened", t.p1(), null).andExpect(status().isNoContent());
        for (String url : List.of("/api/campaigns/" + t.id())) {
            api.get(url, t.p1()).andExpect(jsonPath("$.joinCode").doesNotExist());
            api.get(url, t.dm()).andExpect(jsonPath("$.joinCode").isNotEmpty());
        }
        for (String url : List.of("/api/campaigns", "/api/campaigns/my", "/api/campaigns/recent")) {
            String raw = api.get(url, t.p1()).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
            assertThat(raw).as(url).contains("\"id\":" + t.id()).doesNotContain(t.campaign().get("joinCode").asText());
        }
        // Al unirse, el jugador tampoco recibe el código en la respuesta.
        TestUser late = api.register();
        String joined = api.post("/api/campaigns/join", late, Map.of("code", t.campaign().get("joinCode").asText()))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat(joined).doesNotContain(t.campaign().get("joinCode").asText());

        api.patch("/api/campaigns/" + t.id(), t.dm(), Map.of("active", false)).andExpect(status().isOk());
        api.post("/api/campaigns/" + t.id() + "/transfer-owner?toUserId=" + t.p1().id(), t.dm(), null).andExpect(status().isConflict());
    }

    @Test
    void PM09_endpointsSinCoberturaPrevia() throws Exception {
        Table t = table();
        long pj = character(t.p1(), t.id(), Map.of("userId", t.p1().id(), "name", "Mía"));
        long free = character(t.p1(), 0, Map.of("name", "Sin campaña"));
        // Personajes propios.
        JsonNode mine = api.read(api.get("/api/characters", t.p1()).andExpect(status().isOk()));
        List<String> names = new ArrayList<>();
        mine.forEach(n -> names.add(n.get("name").asText()));
        assertThat(names).contains("Mía", "Sin campaña");
        assertThat(api.read(api.get("/api/characters", t.p2()))).noneMatch(n -> n.get("id").asLong() == pj);
        api.get("/api/characters/" + free, t.p1()).andExpect(jsonPath("$.name").value("Sin campaña"));
        api.delete("/api/characters/" + free, t.p1()).andExpect(status().isNoContent());
        api.get("/api/characters/" + free, t.p1()).andExpect(status().isNotFound());
        // Mis campañas.
        assertThat(api.get("/api/campaigns/my", t.p1()).andReturn().getResponse().getContentAsString()).contains("\"id\":" + t.id());
        // XP por participante.
        api.post("/api/campaigns/" + t.id() + "/xp-logs", t.dm(), Map.of("xpGained", 300, "participantsText", "Mía y compañía"))
                .andExpect(status().isCreated());
        api.get("/api/campaigns/" + t.id() + "/xp-logs/by-participant/" + t.p1().id(), t.p2()).andExpect(status().isOk());
        // Conjuros y dotes caseros en la campaña.
        String id = UUID.randomUUID().toString().substring(0, 6);
        long spell = api.read(api.post("/api/magic/spells", t.dm(), Map.of("schoolCode", "EVOCATION", "classLevels", Map.of("ADEPT", 1),
                "translations", Map.of("es", Map.of("name", "Chispa " + id, "description", "d"))))).get("id").asLong();
        long feat = api.read(api.post("/api/feats", t.dm(), Map.of("code", "PM_" + id,
                "translations", Map.of("es", Map.of("name", "Dote " + id, "benefit", "b"))))).get("id").asLong();
        String hb = "/api/campaigns/" + t.id() + "/homebrew";
        api.post(hb + "/spells/" + spell, t.p1(), null).andExpect(status().isForbidden());
        api.post(hb + "/spells/" + spell, t.dm(), null).andExpect(status().isNoContent());
        api.post(hb + "/feats/" + feat, t.dm(), null).andExpect(status().isNoContent());
        String bundle = api.get(hb, t.p1()).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat(bundle).contains("Chispa " + id).contains("Dote " + id);
        api.delete(hb + "/spells/" + spell, t.p1()).andExpect(status().isForbidden());
        api.delete(hb + "/spells/" + spell, t.dm()).andExpect(status().isNoContent());
        api.delete(hb + "/feats/" + feat, t.dm()).andExpect(status().isNoContent());
        assertThat(api.get(hb, t.p1()).andReturn().getResponse().getContentAsString()).doesNotContain("Chispa " + id).doesNotContain("Dote " + id);
    }
}
