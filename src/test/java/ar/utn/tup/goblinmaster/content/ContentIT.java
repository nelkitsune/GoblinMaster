package ar.utn.tup.goblinmaster.content;

import ar.utn.tup.goblinmaster.common.seed.OfficialContentImporter;
import ar.utn.tup.goblinmaster.support.AbstractIntegrationTest;
import ar.utn.tup.goblinmaster.support.TestApi.TestUser;
import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.http.HttpHeaders;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Casos CO y DB-02/03 de docs/testing.md. */
class ContentIT extends AbstractIntegrationTest {

    @Autowired
    OfficialContentImporter importer;

    private static String uid() {
        return UUID.randomUUID().toString().substring(0, 8);
    }

    private Map<String, Object> spellBody(String es, String en) {
        return Map.of("schoolCode", "EVOCATION", "classLevels", Map.of("ADEPT", 1),
                "translations", Map.of("es", Map.of("name", es, "description", "Desc ES"),
                        "en", Map.of("name", en, "description", "Desc EN")));
    }

    private Map<String, Object> featBody(String code, String es, String en) {
        return Map.of("code", code, "translations", Map.of("es", Map.of("name", es, "benefit", "Beneficio"),
                "en", Map.of("name", en, "benefit", "Benefit")));
    }

    private Map<String, Object> ruleBody(String es) {
        return Map.of("translations", Map.of("es", Map.of("name", es, "description", "Texto", "books", "Estados")));
    }

    @Test
    void CO01_CO03_buscarPorNombreEnCualquierIdioma() throws Exception {
        TestUser u = api.register();
        String id = uid();
        JsonNode spell = api.read(api.post("/api/magic/spells", u, spellBody("Rayo " + id, "Bolt " + id)).andExpect(status().isCreated()));
        assertThat(spell.get("ownerUserId").asLong()).isEqualTo(u.id());

        for (String lang : List.of("es", "en")) {
            for (String q : List.of("Rayo " + id, "Bolt " + id)) {
                JsonNode found = api.read(api.perform(get("/api/magic/spells").param("q", q).header(HttpHeaders.ACCEPT_LANGUAGE, lang), u, null));
                assertThat(found.findValuesAsText("id")).as("conjuro '%s' con UI %s", q, lang).contains(spell.get("id").asText());
            }
        }

        api.post("/api/feats", u, featBody("FEAT_" + id, "Dote " + id, "Feat " + id)).andExpect(status().isCreated());
        JsonNode feats = api.read(api.perform(get("/api/feats/mine").header(HttpHeaders.ACCEPT_LANGUAGE, "es"), u, null));
        assertThat(feats.toString()).contains("Dote " + id);
    }

    @Test
    void CO02_idiomaDelContenidoConFallback() throws Exception {
        TestUser u = api.register();
        String id = uid();
        long spellId = api.read(api.post("/api/magic/spells", u, spellBody("Escudo " + id, "Shield " + id))).get("id").asLong();
        api.get("/api/magic/spells/" + spellId + "?lang=en", u)
                .andExpect(jsonPath("$.name").value("Shield " + id))
                .andExpect(jsonPath("$.alternateName").value("Escudo " + id))
                .andExpect(jsonPath("$.contentLocale").value("en"));
        api.perform(get("/api/magic/spells/" + spellId).header(HttpHeaders.ACCEPT_LANGUAGE, "es"), u, null)
                .andExpect(jsonPath("$.name").value("Escudo " + id));

        long ruleId = api.read(api.post("/api/rules", u, ruleBody("Solo español " + id))).get("id").asLong();
        api.get("/api/rules/" + ruleId + "?lang=en", u)
                .andExpect(jsonPath("$.name").value("Solo español " + id))
                .andExpect(jsonPath("$.contentLocale").value("es"));
    }

    @Test
    void CO04_unUsuarioNoCreaContenidoOficial() throws Exception {
        TestUser u = api.register();
        api.post("/api/rules/official", u, ruleBody("Oficial " + uid())).andExpect(status().isForbidden());
        Map<String, Object> feat = new java.util.HashMap<>(featBody("OFF_" + uid(), "Oficial", "Official"));
        feat.put("official", true);
        JsonNode created = api.read(api.post("/api/feats", u, feat));
        if (created.has("official")) assertThat(created.get("official").asBoolean()).isFalse();
    }

    @Test
    void CO05_CO06_CO11_visibilidadDelContenidoCasero() throws Exception {
        TestUser dm = api.register();
        TestUser player = api.register();
        TestUser other = api.register();
        JsonNode campaign = api.createCampaign(dm);
        api.join(player, campaign);
        long ruleId = api.read(api.post("/api/rules", dm, ruleBody("Casera " + uid()))).get("id").asLong();

        api.get("/api/rules/" + ruleId, player).andExpect(status().isNotFound());
        api.post("/api/campaigns/" + campaign.get("id") + "/homebrew/rules/" + ruleId, dm, null).andExpect(status().isNoContent());
        api.get("/api/rules/" + ruleId, player).andExpect(status().isOk());
        api.get("/api/rules/" + ruleId, other).andExpect(status().isNotFound());

        long otherRule = api.read(api.post("/api/rules", other, ruleBody("Ajena " + uid()))).get("id").asLong();
        api.post("/api/campaigns/" + campaign.get("id") + "/homebrew/rules/" + otherRule, dm, null).andExpect(status().is4xxClientError());
    }

    @Test
    void CO07_noSeEditaNiBorraContenidoAjeno() throws Exception {
        TestUser owner = api.register();
        TestUser other = api.register();
        long ruleId = api.read(api.post("/api/rules", owner, ruleBody("Mía " + uid()))).get("id").asLong();
        api.patch("/api/rules/" + ruleId, other, ruleBody("Robada")).andExpect(status().is4xxClientError());
        api.delete("/api/rules/" + ruleId, other).andExpect(status().is4xxClientError());
        String id = uid();
        long featId = api.read(api.post("/api/feats", owner, featBody("F_" + id, "D " + id, "F " + id))).get("id").asLong();
        api.put("/api/feats/" + featId, other, featBody("F_" + id, "X", "X")).andExpect(status().is4xxClientError());
        api.delete("/api/feats/" + featId, other).andExpect(status().is4xxClientError());
    }

    @Test
    void CO07b_unAdminModeraLasReglasCaseras() throws Exception {
        TestUser owner = api.register();
        TestUser admin = api.registerAdmin();
        long ruleId = api.read(api.post("/api/rules", owner, ruleBody("Moderada " + uid()))).get("id").asLong();
        api.patch("/api/rules/" + ruleId, admin, ruleBody("Editada " + uid())).andExpect(status().isOk());
        api.delete("/api/rules/" + ruleId, admin).andExpect(status().is2xxSuccessful());
    }

    @Test
    void CO08_traduccionesSoloParaElAutor() throws Exception {
        TestUser owner = api.register();
        TestUser other = api.register();
        long ruleId = api.read(api.post("/api/rules", owner, ruleBody("Trad " + uid()))).get("id").asLong();
        api.get("/api/rules/" + ruleId + "/translations", owner).andExpect(status().isOk()).andExpect(jsonPath("$.es.name").exists());
        api.get("/api/rules/" + ruleId + "/translations", other).andExpect(status().is4xxClientError());
    }

    @Test
    void CO08b_anonimoRecibe401() throws Exception {
        TestUser owner = api.register();
        long ruleId = api.read(api.post("/api/rules", owner, ruleBody("Trad " + uid()))).get("id").asLong();
        api.get("/api/rules/" + ruleId + "/translations", null).andExpect(status().isUnauthorized());
    }

    @Test
    void CO09_sinNombreEnNingunIdioma() throws Exception {
        TestUser u = api.register();
        api.post("/api/rules", u, Map.of("translations", Map.of())).andExpect(status().isBadRequest());
        api.post("/api/rules", u, Map.of("translations", Map.of("es", Map.of("description", "sin nombre")))).andExpect(status().isBadRequest());
    }

    @Test
    void CO14_laBusquedaDeConjurosConTopeDevuelveElTotalYPrimeroLosQueEmpiezan() throws Exception {
        // D4: con limit se devuelven como máximo N, primero los nombres que empiezan con q (sin
        // importar acentos), y X-Total-Count trae el total.
        TestUser u = api.register();
        String id = uid().toLowerCase();
        for (String[] n : new String[][] {
                {"Muro de " + id, "Wall of " + id},
                {"Árco " + id, "Arc " + id},
                {id + " brillante", "Bright " + id}}) {
            api.post("/api/magic/spells", u, spellBody(n[0], n[1])).andExpect(status().isCreated());
        }
        var limited = api.perform(get("/api/magic/spells").param("q", id).param("limit", "2")
                        .header(HttpHeaders.ACCEPT_LANGUAGE, "es"), u, null)
                .andExpect(status().isOk())
                .andExpect(header().string("X-Total-Count", "3"));
        JsonNode items = api.read(limited);
        assertThat(items).hasSize(2);
        assertThat(items.get(0).get("name").asText()).isEqualTo(id + " brillante");
        assertThat(items.get(1).get("name").asText()).isEqualTo("Árco " + id);

        // Sin limit, la respuesta es la de siempre: todas las coincidencias en orden alfabético.
        JsonNode all = api.read(api.perform(get("/api/magic/spells").param("q", id)
                .header(HttpHeaders.ACCEPT_LANGUAGE, "es"), u, null).andExpect(header().string("X-Total-Count", "3")));
        assertThat(all).hasSize(3);
        // El tope máximo es 200, aunque se pida más.
        api.perform(get("/api/magic/spells").param("q", id).param("limit", "100000"), u, null).andExpect(status().isOk());
    }

    @Test
    void CO09b_losTextosTienenTamanoMaximo() throws Exception {
        // S14: RuleTextDto.description admite hasta 50.000 caracteres.
        TestUser u = api.register();
        String name = "Larga " + uid();
        api.post("/api/rules", u, Map.of("translations", Map.of("es",
                        Map.of("name", name, "description", "x".repeat(50_001), "books", "Estados"))))
                .andExpect(status().isBadRequest());
        api.post("/api/rules", u, Map.of("translations", Map.of("es",
                        Map.of("name", name, "description", "x".repeat(50_000), "books", "Estados"))))
                .andExpect(status().isCreated());
    }

    @Test
    void CO10_noSeBorraUnaDoteQueEsPrerrequisito() throws Exception {
        TestUser u = api.register();
        String id = uid();
        long base = api.read(api.post("/api/feats", u, featBody("BASE_" + id, "Base " + id, "Base " + id))).get("id").asLong();
        Map<String, Object> child = new java.util.HashMap<>(featBody("CHILD_" + id, "Hija " + id, "Child " + id));
        child.put("prereqGroups", List.of(Map.of("groupIndex", 0, "conditions", List.of(Map.of("kind", "FEAT", "featId", base)))));
        api.post("/api/feats", u, child).andExpect(status().isCreated());
        api.delete("/api/feats/" + base, u).andExpect(status().isConflict());
    }

    @Test
    void CO12_paginaDeDotesConTamanoExcesivo() throws Exception {
        api.get("/api/feats?size=51", null).andExpect(status().isBadRequest());
        api.get("/api/feats?size=12", null).andExpect(status().isOk());
    }

    @Test
    void DB02_restriccionesDeLaBase() {
        TestUser u;
        try {
            u = api.register();
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
        org.assertj.core.api.Assertions.assertThatThrownBy(() ->
                jdbc.update("UPDATE users SET user_code = (SELECT c FROM (SELECT user_code c FROM users WHERE id <> ? LIMIT 1) t) WHERE id = ?", u.id(), u.id()))
                .as("user_code único").isInstanceOf(org.springframework.dao.DataIntegrityViolationException.class);
    }

    @Test
    void DB03_borrarUnConjuroBorraSusTraducciones() throws Exception {
        TestUser u = api.register();
        String id = uid();
        long spellId = api.read(api.post("/api/magic/spells", u, spellBody("Borrar " + id, "Delete " + id))).get("id").asLong();
        api.delete("/api/magic/spells/" + spellId, u).andExpect(status().is2xxSuccessful());
        Integer left = jdbc.queryForObject("SELECT COUNT(*) FROM spell_translations WHERE spell_id = ?", Integer.class, spellId);
        assertThat(left).isZero();
    }

    @Test
    void CO13_elImportadorEsIdempotente() throws Exception {
        var args = new DefaultApplicationArguments("--" + OfficialContentImporter.OPTION);
        importer.run(args);
        long[] first = counts();
        importer.run(args);
        long[] second = counts();
        assertThat(first[0]).isGreaterThan(1000);
        assertThat(second).containsExactly(first);
    }

    private long[] counts() {
        return new long[]{
                jdbc.queryForObject("SELECT COUNT(*) FROM spells WHERE external_id IS NOT NULL", Long.class),
                jdbc.queryForObject("SELECT COUNT(*) FROM feats WHERE external_id IS NOT NULL", Long.class),
                jdbc.queryForObject("SELECT COUNT(*) FROM rules WHERE external_id IS NOT NULL", Long.class),
                jdbc.queryForObject("SELECT COUNT(*) FROM spell_translations", Long.class)
        };
    }
}
