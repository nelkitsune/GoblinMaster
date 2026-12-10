package ar.utn.tup.goblinmaster.treasury;

import ar.utn.tup.goblinmaster.support.TestApi;
import ar.utn.tup.goblinmaster.support.TestApi.TestUser;
import ar.utn.tup.goblinmaster.treasury.money.Coins;
import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Mesa de prueba y atajos para operar la tesorería en los IT. */
class TreasuryFixtures {

    private final TestApi api;

    TreasuryFixtures(TestApi api) {
        this.api = api;
    }

    /** Director, dos jugadores con un PJ cada uno y un PNJ (oculto, como entran los PNJ). */
    record Table(TestUser dm, TestUser p1, TestUser p2, long id, long pc1, long pc2, long npc) {}

    Table table() throws Exception {
        TestUser dm = api.register();
        TestUser p1 = api.register();
        TestUser p2 = api.register();
        JsonNode c = api.createCampaign(dm);
        api.join(p1, c);
        api.join(p2, c);
        long id = c.get("id").asLong();
        long pc1 = character(p1, id, Map.of("userId", p1.id(), "name", "Brena"));
        long pc2 = character(p2, id, Map.of("userId", p2.id(), "name", "Tobías"));
        long npc = character(dm, id, Map.of("isNpc", true, "name", "Prestamista"));
        return new Table(dm, p1, p2, id, pc1, pc2, npc);
    }

    long character(TestUser as, long campaignId, Map<String, Object> extra) throws Exception {
        Map<String, Object> body = new HashMap<>(Map.of("name", "PJ " + as.username(), "maxHp", 10, "baseInitiative", 1));
        body.putAll(extra);
        long id = api.read(api.post("/api/characters", as, body).andExpect(status().isCreated())).get("id").asLong();
        api.post("/api/characters/" + id + "/campaigns/" + campaignId, as, null).andExpect(status().isNoContent());
        return id;
    }

    static String base(long campaignId) {
        return "/api/campaigns/" + campaignId + "/treasury";
    }

    JsonNode summary(TestUser as, long campaignId) throws Exception {
        return api.read(api.get(base(campaignId), as).andExpect(status().isOk()));
    }

    /** Id del monedero del personaje en la campaña (abre la tesorería como director para crearlo). */
    long walletOf(Table t, long characterId) throws Exception {
        for (JsonNode w : summary(t.dm(), t.id()).get("characterWallets")) {
            if (w.get("characterId").asLong() == characterId) {
                return w.get("id").asLong();
            }
        }
        throw new AssertionError("sin monedero para el personaje " + characterId);
    }

    long entity(Table t, Map<String, Object> body) throws Exception {
        return api.read(api.post(base(t.id()) + "/wallets", t.dm(), body).andExpect(status().isCreated())).get("id").asLong();
    }

    ResultActions move(TestUser as, long campaignId, Map<String, Object> body, String key) throws Exception {
        var req = MockMvcRequestBuilders.post(base(campaignId) + "/movements");
        if (key != null) {
            req.header("Idempotency-Key", key);
        }
        return api.perform(req, as, body);
    }

    ResultActions move(TestUser as, long campaignId, Map<String, Object> body) throws Exception {
        return move(as, campaignId, body, newKey());
    }

    ResultActions correct(TestUser as, long campaignId, long movementId, String description) throws Exception {
        var req = MockMvcRequestBuilders.post(base(campaignId) + "/movements/" + movementId + "/correct")
                .header("Idempotency-Key", newKey());
        return api.perform(req, as, description == null ? Map.of() : Map.of("description", description));
    }

    static String newKey() {
        return UUID.randomUUID().toString();
    }

    static Map<String, Object> deposit(long walletId, Map<String, String> coins) {
        return Map.of("type", "DEPOSIT", "targetWalletId", walletId, "coins", coins);
    }

    static Map<String, Object> withdraw(long walletId, Map<String, String> coins) {
        return Map.of("type", "WITHDRAWAL", "sourceWalletId", walletId, "coins", coins);
    }

    static Map<String, Object> transfer(long from, long to, Map<String, String> coins) {
        return Map.of("type", "TRANSFER", "sourceWalletId", from, "targetWalletId", to, "coins", coins);
    }

    Coins balance(long walletId) {
        return api.jdbc().queryForObject("SELECT pt, po, pp, pc FROM wallets WHERE id = ?",
                (rs, i) -> new Coins(rs.getLong(1), rs.getLong(2), rs.getLong(3), rs.getLong(4)), walletId);
    }

    int movementCount(long campaignId) {
        return api.jdbc().queryForObject("SELECT COUNT(*) FROM wallet_movements WHERE campaign_id = ?", Integer.class, campaignId);
    }

    /** La suma de los asientos de un monedero es su saldo, denominación por denominación. */
    void assertLedgerMatches(long walletId) {
        Coins sum = api.jdbc().queryForObject(
                "SELECT COALESCE(SUM(d_pt),0), COALESCE(SUM(d_po),0), COALESCE(SUM(d_pp),0), COALESCE(SUM(d_pc),0) "
                        + "FROM wallet_movement_entries WHERE wallet_id = ?",
                (rs, i) -> new Coins(rs.getLong(1), rs.getLong(2), rs.getLong(3), rs.getLong(4)), walletId);
        assertThat(sum).as("asientos del monedero %d", walletId).isEqualTo(balance(walletId));
    }
}
