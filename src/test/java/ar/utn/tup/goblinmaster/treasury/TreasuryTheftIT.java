package ar.utn.tup.goblinmaster.treasury;

import ar.utn.tup.goblinmaster.support.AbstractIntegrationTest;
import ar.utn.tup.goblinmaster.support.TestApi.TestUser;
import ar.utn.tup.goblinmaster.treasury.TreasuryFixtures.Table;
import ar.utn.tup.goblinmaster.treasury.money.Coins;
import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataAccessException;

import java.util.HashMap;
import java.util.Map;

import static ar.utn.tup.goblinmaster.treasury.TreasuryFixtures.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** TT-01..11: robos del director, ocultos para el jugador hasta que se dé cuenta o se revelen (V59). */
class TreasuryTheftIT extends AbstractIntegrationTest {

    private TreasuryFixtures fx;

    @BeforeEach
    void fixtures() {
        fx = new TreasuryFixtures(api);
    }

    /** Robo de {@code coins} desde {@code from}; {@code to} y {@code roll} ({dc, result}) opcionales. */
    private static Map<String, Object> theft(long from, Long to, Map<String, String> coins, int[] roll) {
        Map<String, Object> body = new HashMap<>(Map.of("type", "THEFT", "sourceWalletId", from, "coins", coins));
        if (to != null) body.put("targetWalletId", to);
        if (roll != null) body.put("perception", Map.of("dc", roll[0], "result", roll[1]));
        return body;
    }

    private JsonNode history(TestUser as, long campaignId) throws Exception {
        return api.read(api.get(base(campaignId) + "/movements", as).andExpect(status().isOk()));
    }

    private static boolean hasMovement(JsonNode list, long id) {
        for (JsonNode m : list) {
            if (m.get("id").asLong() == id) return true;
        }
        return false;
    }

    /** Monedero del jugador con 10 PO y el del PNJ (el ladrón). */
    private long[] loaded(Table t) throws Exception {
        long victim = fx.walletOf(t, t.pc1());
        long thief = fx.walletOf(t, t.npc());
        fx.move(t.dm(), t.id(), deposit(victim, Map.of("po", "10"))).andExpect(status().isCreated());
        return new long[]{victim, thief};
    }

    @Test
    void TT01_unRoboSinTiradaQuedaOcultoParaElJugador() throws Exception {
        Table t = fx.table();
        long[] w = loaded(t);
        JsonNode m = api.read(fx.move(t.dm(), t.id(), theft(w[0], w[1], Map.of("po", "3"), null))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.type").value("THEFT"))
                .andExpect(jsonPath("$.concealed").value(true))
                .andExpect(jsonPath("$.theft.noticed").value(false))
                .andExpect(jsonPath("$.theft.dc").isEmpty()));
        long id = m.get("id").asLong();

        assertThat(fx.balance(w[0])).isEqualTo(new Coins(0, 7, 0, 0));
        assertThat(hasMovement(history(t.p1(), t.id()), id)).isFalse();
        assertThat(history(t.p1(), t.id())).hasSize(1); // solo el ingreso
        assertThat(hasMovement(api.read(api.get(base(t.id()) + "/movements?walletId=" + w[0], t.p1())), id)).isFalse();
        // El director lo ve, marcado como oculto.
        JsonNode dm = history(t.dm(), t.id()).get(0);
        assertThat(dm.get("id").asLong()).isEqualTo(id);
        assertThat(dm.get("concealed").asBoolean()).isTrue();
    }

    @Test
    void TT02_conDestinoElLadronRecibeLasMonedasYElLibroCuadra() throws Exception {
        Table t = fx.table();
        long[] w = loaded(t);
        fx.move(t.dm(), t.id(), theft(w[0], w[1], Map.of("pc", "5"), null)).andExpect(status().isCreated());
        // Paga con vuelto: rompe una moneda de oro.
        assertThat(fx.balance(w[0])).isEqualTo(new Coins(0, 9, 9, 5));
        assertThat(fx.balance(w[1])).isEqualTo(new Coins(0, 0, 0, 5));
        fx.assertLedgerMatches(w[0]);
        fx.assertLedgerMatches(w[1]);
    }

    @Test
    void TT03_sinDestinoElDineroDesaparece() throws Exception {
        Table t = fx.table();
        long[] w = loaded(t);
        fx.move(t.dm(), t.id(), theft(w[0], null, Map.of("po", "10"), null))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.target").isEmpty());
        assertThat(fx.balance(w[0])).isEqualTo(Coins.ZERO);
        fx.assertLedgerMatches(w[0]);
    }

    @Test
    void TT04_siElJugadorSePercataLoVeSinLosDatosDeLaTirada() throws Exception {
        Table t = fx.table();
        long[] w = loaded(t);
        long id = api.read(fx.move(t.dm(), t.id(), theft(w[0], w[1], Map.of("po", "2"), new int[]{15, 15}))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.concealed").value(false))
                .andExpect(jsonPath("$.theft.noticed").value(true))
                .andExpect(jsonPath("$.theft.dc").value(15))
                .andExpect(jsonPath("$.theft.perception").value(15))).get("id").asLong();

        JsonNode seen = history(t.p1(), t.id()).get(0);
        assertThat(seen.get("id").asLong()).isEqualTo(id);
        assertThat(seen.get("type").asText()).isEqualTo("THEFT");
        assertThat(seen.get("theft").isNull()).isTrue();
        assertThat(seen.get("concealed").asBoolean()).isFalse();
        // El ladrón es un PNJ oculto: sale anónimo.
        assertThat(seen.get("target").get("hidden").asBoolean()).isTrue();
    }

    @Test
    void TT05_conPercepcionMenorQueLaCdQuedaOculto() throws Exception {
        Table t = fx.table();
        long[] w = loaded(t);
        long id = api.read(fx.move(t.dm(), t.id(), theft(w[0], w[1], Map.of("po", "2"), new int[]{18, 17}))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.concealed").value(true))
                .andExpect(jsonPath("$.theft.noticed").value(false))).get("id").asLong();
        assertThat(hasMovement(history(t.p1(), t.id()), id)).isFalse();

        // La vista previa anticipa si se da cuenta, sin guardar nada.
        int before = fx.movementCount(t.id());
        api.post(base(t.id()) + "/movements/preview", t.dm(), theft(w[0], w[1], Map.of("po", "1"), new int[]{12, 20}))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.noticed").value(true));
        api.post(base(t.id()) + "/movements/preview", t.dm(), theft(w[0], null, Map.of("po", "1"), null))
                .andExpect(jsonPath("$.noticed").value(false));
        assertThat(fx.movementCount(t.id())).isEqualTo(before);
    }

    @Test
    void TT06_revelarMuestraElRoboYSuCorreccionAlJugador() throws Exception {
        Table t = fx.table();
        long[] w = loaded(t);
        long id = api.read(fx.move(t.dm(), t.id(), theft(w[0], w[1], Map.of("po", "4"), null))).get("id").asLong();
        long fix = api.read(fx.correct(t.dm(), t.id(), id, "Lo devuelve").andExpect(status().isCreated())).get("id").asLong();
        assertThat(history(t.p1(), t.id())).hasSize(1);

        api.post(base(t.id()) + "/movements/" + id + "/reveal", t.dm(), null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.concealed").value(false))
                .andExpect(jsonPath("$.revealedAt").isNotEmpty());
        JsonNode seen = history(t.p1(), t.id());
        assertThat(hasMovement(seen, id)).isTrue();
        assertThat(hasMovement(seen, fix)).isTrue();
        assertThat(seen.get(0).get("revealedAt").isNull()).isFalse();

        // Revelar otra vez no cambia nada; un movimiento que no está oculto da 409.
        api.post(base(t.id()) + "/movements/" + id + "/reveal", t.dm(), null).andExpect(status().isOk());
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM wallet_movement_reveals WHERE movement_id IN (?, ?)",
                Integer.class, id, fix)).isEqualTo(2);
        long deposit = history(t.dm(), t.id()).get(2).get("id").asLong();
        api.post(base(t.id()) + "/movements/" + deposit + "/reveal", t.dm(), null).andExpect(status().isConflict());
    }

    @Test
    void TT07_laCorreccionDeUnRoboOcultoTambienQuedaOculta() throws Exception {
        Table t = fx.table();
        long[] w = loaded(t);
        long id = api.read(fx.move(t.dm(), t.id(), theft(w[0], w[1], Map.of("po", "4"), null))).get("id").asLong();
        fx.correct(t.dm(), t.id(), id, null)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.concealed").value(true));
        assertThat(fx.balance(w[0])).isEqualTo(new Coins(0, 10, 0, 0));
        assertThat(fx.balance(w[1])).isEqualTo(Coins.ZERO);
        assertThat(history(t.p1(), t.id())).hasSize(1);

        // La corrección de un robo que el jugador vio no se oculta.
        long seen = api.read(fx.move(t.dm(), t.id(), theft(w[0], w[1], Map.of("po", "1"), new int[]{5, 9}))).get("id").asLong();
        fx.correct(t.dm(), t.id(), seen, null).andExpect(jsonPath("$.concealed").value(false));
        assertThat(history(t.p1(), t.id())).hasSize(3);
    }

    @Test
    void TT08_unJugadorNoRobaNiRevela() throws Exception {
        Table t = fx.table();
        long[] w = loaded(t);
        long other = fx.walletOf(t, t.pc2());
        fx.move(t.p1(), t.id(), theft(w[0], other, Map.of("po", "1"), null)).andExpect(status().isForbidden());
        long id = api.read(fx.move(t.dm(), t.id(), theft(w[0], w[1], Map.of("po", "1"), null))).get("id").asLong();
        api.post(base(t.id()) + "/movements/" + id + "/reveal", t.p1(), null).andExpect(status().isForbidden());
        assertThat(history(t.p1(), t.id())).hasSize(1);
    }

    @Test
    void TT09_sinFondosOConLaCampanaArchivadaNoHayRobo() throws Exception {
        Table t = fx.table();
        long[] w = loaded(t);
        int before = fx.movementCount(t.id());
        fx.move(t.dm(), t.id(), theft(w[0], w[1], Map.of("po", "11"), null)).andExpect(status().isConflict());
        assertThat(fx.balance(w[0])).isEqualTo(new Coins(0, 10, 0, 0));

        long id = api.read(fx.move(t.dm(), t.id(), theft(w[0], w[1], Map.of("po", "1"), null))).get("id").asLong();
        jdbc.update("UPDATE campaigns SET active = 0 WHERE id = ?", t.id());
        fx.move(t.dm(), t.id(), theft(w[0], w[1], Map.of("po", "1"), null)).andExpect(status().isConflict());
        api.post(base(t.id()) + "/movements/" + id + "/reveal", t.dm(), null).andExpect(status().isConflict());
        assertThat(fx.movementCount(t.id())).isEqualTo(before + 1);
    }

    @Test
    void TT10_laTiradaEntraEnLaClaveDeIdempotenciaYSoloVaEnUnRobo() throws Exception {
        Table t = fx.table();
        long[] w = loaded(t);
        String key = newKey();
        fx.move(t.dm(), t.id(), theft(w[0], w[1], Map.of("po", "1"), new int[]{15, 10}), key).andExpect(status().isCreated());
        fx.move(t.dm(), t.id(), theft(w[0], w[1], Map.of("po", "1"), new int[]{15, 10}), key).andExpect(status().isOk());
        fx.move(t.dm(), t.id(), theft(w[0], w[1], Map.of("po", "1"), new int[]{15, 16}), key).andExpect(status().isConflict());

        Map<String, Object> deposit = new HashMap<>(deposit(w[0], Map.of("po", "1")));
        deposit.put("perception", Map.of("dc", 10, "result", 10));
        fx.move(t.dm(), t.id(), deposit).andExpect(status().isBadRequest());
        fx.move(t.dm(), t.id(), theft(w[0], w[1], Map.of("po", "1"), new int[]{1000, 3})).andExpect(status().isBadRequest());
        fx.move(t.dm(), t.id(), theft(w[0], w[0], Map.of("po", "1"), null)).andExpect(status().isBadRequest());
    }

    @Test
    void TT11_laBaseRechazaRobosMalFormadosYOcultarOtrosMovimientos() throws Exception {
        Table t = fx.table();
        long[] w = loaded(t);
        long user = jdbc.queryForObject("SELECT actor_user_id FROM wallet_movements WHERE campaign_id = ?", Long.class, t.id());
        String insert = "INSERT INTO wallet_movements (campaign_id, type, source_wallet_id, target_wallet_id, amount_cp, req_po, "
                + "actor_user_id, concealed, theft_dc, theft_perception, theft_noticed, idempotency_key, request_hash) "
                + "VALUES (?, ?, ?, NULL, 100, 1, ?, ?, ?, ?, ?, ?, REPEAT('a', 64))";
        // Un ingreso no puede estar oculto.
        assertThatThrownBy(() -> jdbc.update(insert.replace("?, NULL", "NULL, ?"), t.id(), "DEPOSIT", w[0], user, true, null, null, null, newKey()))
                .isInstanceOf(DataAccessException.class).hasMessageContaining("chk_wm_concealed");
        // Un robo sin "se dio cuenta", con media tirada, o notado y oculto.
        assertThatThrownBy(() -> jdbc.update(insert, t.id(), "THEFT", w[0], user, false, null, null, null, newKey()))
                .isInstanceOf(DataAccessException.class).hasMessageContaining("chk_wm_theft_shape");
        assertThatThrownBy(() -> jdbc.update(insert, t.id(), "THEFT", w[0], user, false, 15, null, true, newKey()))
                .isInstanceOf(DataAccessException.class).hasMessageContaining("chk_wm_theft_roll");
        assertThatThrownBy(() -> jdbc.update(insert, t.id(), "THEFT", w[0], user, true, 15, 18, true, newKey()))
                .isInstanceOf(DataAccessException.class).hasMessageContaining("chk_wm_concealed");
        // Bien formado: pasa.
        jdbc.update(insert, t.id(), "THEFT", w[0], user, true, 15, 10, false, newKey());
    }
}
