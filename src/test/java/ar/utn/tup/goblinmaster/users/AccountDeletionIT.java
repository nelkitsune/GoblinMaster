package ar.utn.tup.goblinmaster.users;

import ar.utn.tup.goblinmaster.support.AbstractIntegrationTest;
import ar.utn.tup.goblinmaster.support.TestApi.TestUser;
import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static ar.utn.tup.goblinmaster.support.TestApi.PASSWORD;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** US-07: baja de la propia cuenta. */
class AccountDeletionIT extends AbstractIntegrationTest {

    private void deleteAccount(TestUser u) throws Exception {
        api.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete("/api/users/me"), u,
                Map.of("password", PASSWORD)).andExpect(status().isNoContent());
    }

    @Test
    void exigeLaContrasenaCorrecta() throws Exception {
        TestUser u = api.register();
        api.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete("/api/users/me"), u,
                Map.of("password", "Otra1234!")).andExpect(status().isBadRequest());
        api.get("/auth/me", u).andExpect(status().isOk());
    }

    @Test
    void anonimizaLaCuentaCierraLaSesionYLiberaElEmail() throws Exception {
        TestUser u = api.register();
        deleteAccount(u);

        api.get("/auth/me", u).andExpect(status().isUnauthorized());
        api.perform(post("/auth/login"), null, Map.of("email", u.email(), "password", PASSWORD)).andExpect(status().isUnauthorized());
        Map<String, Object> row = jdbc.queryForMap("SELECT email, username, active, deleted_at FROM users WHERE id = ?", u.id());
        assertThat(row.get("email")).isEqualTo("deleted-" + u.id() + "@invalid");
        assertThat(row.get("username")).isEqualTo("usuario-eliminado-" + u.id());
        assertThat(row.get("active")).isIn(false, 0, (byte) 0);
        assertThat(row.get("deleted_at")).isNotNull();

        // Se puede volver a registrar con el mismo email.
        api.perform(post("/auth/register"), null, Map.of("username", u.username(), "email", u.email(), "password", PASSWORD, "acceptTerms", true))
                .andExpect(status().isOk());

        // Un administrador no puede reactivar una cuenta dada de baja.
        TestUser admin = api.registerAdmin();
        api.post("/api/users/" + u.id() + "/restore", admin, null).andExpect(status().isNotFound());
    }

    @Test
    void laDireccionPasaAlJugadorMasAntiguoOLaCampanaSeArchiva() throws Exception {
        TestUser dm = api.register();
        TestUser first = api.register();
        TestUser second = api.register();
        JsonNode shared = api.createCampaign(dm);
        api.join(first, shared);
        api.join(second, shared);
        JsonNode alone = api.createCampaign(dm);
        // Un personaje del director asignado a un jugador sigue siendo administrable por el nuevo director.
        long charId = api.read(api.post("/api/characters", dm, Map.of("name", "Heredado", "maxHp", 10, "baseInitiative", 0, "isNpc", false, "userId", first.id()))).get("id").asLong();
        api.post("/api/characters/" + charId + "/campaigns/" + shared.get("id"), dm, null).andExpect(status().is2xxSuccessful());

        deleteAccount(dm);

        api.get("/api/campaigns/" + shared.get("id"), first)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ownerId").value(first.id()))
                .andExpect(jsonPath("$.active").value(true));
        api.get("/api/campaigns/" + shared.get("id") + "/members", second).andExpect(jsonPath("$", hasSize(2)));
        api.patch("/api/characters/" + charId, first, Map.of("name", "Heredado", "maxHp", 12, "baseInitiative", 0, "isNpc", false, "userId", first.id()))
                .andExpect(status().isOk());
        Map<String, Object> archived = jdbc.queryForMap("SELECT active, deleted_at FROM campaigns WHERE id = ?", alone.get("id").asLong());
        assertThat(archived.get("active")).isIn(false, 0, (byte) 0);
        assertThat(archived.get("deleted_at")).isNotNull();
    }

    @Test
    void borraElContenidoCaseroIncluidoElQueEsPrerrequisitoDeOtraDote() throws Exception {
        TestUser author = api.register();
        TestUser other = api.register();
        JsonNode campaign = api.createCampaign(other);
        api.join(author, campaign);
        long ruleId = api.read(api.post("/api/rules", author, Map.of("translations", Map.of("es", Map.of("name", "Mía", "description", "D"))))).get("id").asLong();
        long featId = api.read(api.post("/api/feats", author, Map.of("code", "DEL_" + author.id(),
                "translations", Map.of("es", Map.of("name", "Base", "benefit", "B"))))).get("id").asLong();
        long dependent = api.read(api.post("/api/feats", other, Map.of("code", "DEP_" + other.id(),
                "translations", Map.of("es", Map.of("name", "Depende", "benefit", "B")),
                "prereqGroups", List.of(Map.of("groupIndex", 0, "conditions", List.of(Map.of("kind", "FEAT", "featId", featId)))))))
                .get("id").asLong();

        deleteAccount(author);

        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM rules WHERE id = ?", Integer.class, ruleId)).isZero();
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM feats WHERE id = ?", Integer.class, featId)).isZero();
        api.get("/api/feats/" + dependent, other).andExpect(status().isOk());
        api.get("/api/campaigns/" + campaign.get("id") + "/members", other).andExpect(jsonPath("$", hasSize(1)));
    }

    @Test
    void susPersonajesPasanAlDirectorOSeBorranSiNoEstanEnNingunaCampana() throws Exception {
        TestUser dm = api.register();
        TestUser player = api.register();
        JsonNode c = api.createCampaign(dm);
        api.join(player, c);
        long inCampaign = api.read(api.post("/api/characters", player, Map.of("name", "Guerrero", "maxHp", 10, "baseInitiative", 1, "isNpc", false, "userId", player.id()))).get("id").asLong();
        api.post("/api/characters/" + inCampaign + "/campaigns/" + c.get("id"), player, null).andExpect(status().is2xxSuccessful());
        long loose = api.read(api.post("/api/characters", player, Map.of("name", "Suelto", "maxHp", 5, "baseInitiative", 0, "isNpc", false))).get("id").asLong();

        deleteAccount(player);

        Map<String, Object> row = jdbc.queryForMap("SELECT user_id, is_npc, created_by_user_id FROM characters WHERE id = ?", inCampaign);
        assertThat(row.get("user_id")).isNull();
        assertThat(((Number) row.get("created_by_user_id")).longValue()).isEqualTo(dm.id());
        assertThat(jdbc.queryForObject("SELECT deleted_at IS NOT NULL FROM characters WHERE id = ?", Boolean.class, loose)).isTrue();
    }

    /** Tesorería: el historial es permanente. Los movimientos quedan, con el autor anónimo. */
    @Test
    void losMovimientosDeLaTesoreriaSeConservanConElAutorAnonimo() throws Exception {
        TestUser dm = api.register();
        TestUser player = api.register();
        JsonNode campaign = api.createCampaign(dm);
        api.join(player, campaign);
        long cid = campaign.get("id").asLong();
        long pc = api.read(api.post("/api/characters", player,
                Map.of("name", "Vela", "maxHp", 10, "baseInitiative", 1, "userId", player.id()))
                .andExpect(status().isCreated())).get("id").asLong();
        api.post("/api/characters/" + pc + "/campaigns/" + cid, player, null).andExpect(status().isNoContent());
        String base = "/api/campaigns/" + cid + "/treasury";
        long wallet = api.read(api.get(base, dm).andExpect(status().isOk())).get("characterWallets").get(0).get("id").asLong();
        api.perform(post(base + "/movements").header("Idempotency-Key", "baja-cuenta-1"), player,
                Map.of("type", "DEPOSIT", "targetWalletId", wallet, "coins", Map.of("po", "12"))).andExpect(status().isCreated());

        deleteAccount(player);

        JsonNode history = api.read(api.get(base + "/movements", dm).andExpect(status().isOk()));
        assertThat(history).hasSize(1);
        assertThat(history.get(0).get("actorUsername").isNull()).isTrue();
        assertThat(history.get(0).get("requested").get("po").asLong()).isEqualTo(12);
        assertThat(jdbc.queryForObject("SELECT po FROM wallets WHERE id = ?", Long.class, wallet)).isEqualTo(12L);
        // El PJ pasó a ser un PNJ: su monedero lo administra el director.
        api.perform(post(base + "/movements").header("Idempotency-Key", "baja-cuenta-2"), dm,
                Map.of("type", "WITHDRAWAL", "sourceWalletId", wallet, "coins", Map.of("po", "2"))).andExpect(status().isCreated());
    }
}
