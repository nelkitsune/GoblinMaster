package ar.utn.tup.goblinmaster.treasury;

import ar.utn.tup.goblinmaster.support.AbstractIntegrationTest;
import ar.utn.tup.goblinmaster.support.TestApi.TestUser;
import ar.utn.tup.goblinmaster.treasury.TreasuryFixtures.Table;
import ar.utn.tup.goblinmaster.treasury.money.Coins;
import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static ar.utn.tup.goblinmaster.treasury.TreasuryFixtures.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** TP-01..12: quién ve y quién opera cada monedero. Todo se valida en el backend. */
class TreasuryPermissionIT extends AbstractIntegrationTest {

    private TreasuryFixtures fx;

    @BeforeEach
    void fixtures() {
        fx = new TreasuryFixtures(api);
    }

    private static JsonNode find(JsonNode wallets, String field, long value) {
        for (JsonNode w : wallets) {
            if (w.hasNonNull(field) && w.get(field).asLong() == value) return w;
        }
        return null;
    }

    private static List<Long> ids(JsonNode list, String field) {
        List<Long> out = new ArrayList<>();
        list.forEach(n -> out.add(n.get(field).asLong()));
        return out;
    }

    @Test
    void TP01_unSaldoPrivadoNoLoVeOtroJugadorPeroSiElDirector() throws Exception {
        Table t = fx.table();
        long w1 = fx.walletOf(t, t.pc1());
        fx.move(t.dm(), t.id(), deposit(w1, Map.of("po", "40"))).andExpect(status().isCreated());

        // El jugador 2 ve que el personaje existe, pero sin saldo; la ficha del monedero da 404.
        JsonNode other = find(fx.summary(t.p2(), t.id()).get("characterWallets"), "characterId", t.pc1());
        assertThat(other).isNotNull();
        assertThat(other.get("balance").isNull()).isTrue();
        assertThat(other.get("mine").asBoolean()).isFalse();
        api.get(base(t.id()) + "/wallets/" + w1, t.p2()).andExpect(status().isNotFound());
        api.get(base(t.id()) + "/movements?walletId=" + w1, t.p2()).andExpect(status().isNotFound());
        assertThat(api.read(api.get(base(t.id()) + "/movements", t.p2()))).isEmpty();
        assertThat(fx.summary(t.p2(), t.id()).get("visibleTotal").get("totalCp").asLong()).isZero();

        // Su dueño y el director lo ven.
        JsonNode mine = find(fx.summary(t.p1(), t.id()).get("characterWallets"), "characterId", t.pc1());
        assertThat(mine.get("balance").get("po").asLong()).isEqualTo(40);
        assertThat(mine.get("mine").asBoolean()).isTrue();
        assertThat(mine.get("canOperate").asBoolean()).isTrue();
        api.get(base(t.id()) + "/wallets/" + w1, t.dm()).andExpect(status().isOk())
                .andExpect(jsonPath("$.balance.po").value(40));
        assertThat(api.read(api.get(base(t.id()) + "/movements", t.p1()))).hasSize(1);
    }

    @Test
    void TP02_elJugadorDecideMostrarSuSaldoAlGrupo() throws Exception {
        Table t = fx.table();
        long w1 = fx.walletOf(t, t.pc1());
        fx.move(t.dm(), t.id(), deposit(w1, Map.of("po", "40"))).andExpect(status().isCreated());

        // Otro jugador no puede cambiar la visibilidad ajena.
        api.patch(base(t.id()) + "/wallets/" + w1 + "/visibility", t.p2(), Map.of("visibility", "PARTY"))
                .andExpect(status().isNotFound());
        api.patch(base(t.id()) + "/wallets/" + w1 + "/visibility", t.p1(), Map.of("visibility", "PARTY"))
                .andExpect(status().isOk());

        JsonNode other = find(fx.summary(t.p2(), t.id()).get("characterWallets"), "characterId", t.pc1());
        assertThat(other.get("balance").get("po").asLong()).isEqualTo(40);
        api.get(base(t.id()) + "/wallets/" + w1, t.p2()).andExpect(status().isOk());
        // Ver el saldo no da acceso al historial ni a operar.
        api.get(base(t.id()) + "/movements?walletId=" + w1, t.p2()).andExpect(status().isNotFound());
        assertThat(other.get("canOperate").asBoolean()).isFalse();
        fx.move(t.p2(), t.id(), withdraw(w1, Map.of("po", "1"))).andExpect(status().isForbidden());
        assertThat(fx.summary(t.p2(), t.id()).get("visibleTotal").get("po").asLong()).isEqualTo(40);
    }

    @Test
    void TP03_unPnjOcultoNoApareceYEnElHistorialSaleAnonimo() throws Exception {
        Table t = fx.table();
        long npc = fx.walletOf(t, t.npc());
        long w1 = fx.walletOf(t, t.pc1());
        fx.move(t.dm(), t.id(), deposit(npc, Map.of("po", "50"))).andExpect(status().isCreated());
        api.patch(base(t.id()) + "/wallets/" + npc + "/visibility", t.dm(), Map.of("visibility", "PARTY"))
                .andExpect(status().isOk());

        assertThat(find(fx.summary(t.p1(), t.id()).get("characterWallets"), "characterId", t.npc())).isNull();
        api.get(base(t.id()) + "/wallets/" + npc, t.p1()).andExpect(status().isNotFound());

        fx.move(t.dm(), t.id(), transfer(npc, w1, Map.of("po", "10"))).andExpect(status().isCreated());
        JsonNode mov = api.read(api.get(base(t.id()) + "/movements", t.p1())).get(0);
        assertThat(mov.get("source").get("hidden").asBoolean()).isTrue();
        assertThat(mov.get("source").get("walletId").isNull()).isTrue();
        assertThat(mov.get("source").get("label").isNull()).isTrue();
        assertThat(mov.get("target").get("label").asText()).isEqualTo("Brena");
        assertThat(ids(mov.get("entries"), "walletId")).containsExactly(w1);

        // El jugador tampoco puede mandarle dinero (no sabe que existe).
        fx.move(t.p1(), t.id(), transfer(w1, npc, Map.of("po", "1"))).andExpect(status().isNotFound());

        // Cuando el director lo muestra, aparece (y su saldo, porque está en PARTY).
        api.patch("/api/campaigns/" + t.id() + "/characters/" + t.npc() + "/visibility", t.dm(),
                Map.of("visibleToPlayers", true)).andExpect(status().isNoContent());
        JsonNode shown = find(fx.summary(t.p1(), t.id()).get("characterWallets"), "characterId", t.npc());
        assertThat(shown.get("balance").get("po").asLong()).isEqualTo(40);
        assertThat(shown.get("npc").asBoolean()).isTrue();
    }

    @Test
    void TP04_elJugadorSoloOperaSusPropiosMonederos() throws Exception {
        Table t = fx.table();
        long w1 = fx.walletOf(t, t.pc1());
        long w2 = fx.walletOf(t, t.pc2());
        long npc = fx.walletOf(t, t.npc());
        fx.move(t.dm(), t.id(), deposit(w2, Map.of("po", "5"))).andExpect(status().isCreated());

        fx.move(t.p1(), t.id(), deposit(w1, Map.of("po", "12"))).andExpect(status().isCreated());
        fx.move(t.p1(), t.id(), withdraw(w1, Map.of("po", "2"))).andExpect(status().isCreated());
        fx.move(t.p1(), t.id(), deposit(w2, Map.of("po", "1"))).andExpect(status().isForbidden());
        fx.move(t.p1(), t.id(), withdraw(w2, Map.of("po", "1"))).andExpect(status().isForbidden());
        fx.move(t.p1(), t.id(), Map.of("type", "EXCHANGE", "sourceWalletId", w2, "exchangeFrom", "PO", "exchangeTo", "PP"))
                .andExpect(status().isForbidden());
        // El monedero de un PNJ oculto ni siquiera existe para el jugador.
        fx.move(t.p1(), t.id(), deposit(npc, Map.of("po", "1"))).andExpect(status().isNotFound());

        // Ajustes y correcciones son del director.
        fx.move(t.p1(), t.id(), Map.of("type", "ADJUSTMENT", "targetWalletId", w1, "coins", Map.of("po", "1")))
                .andExpect(status().isForbidden());
        long dep = api.read(api.get(base(t.id()) + "/movements", t.p1())).get(0).get("id").asLong();
        fx.correct(t.p1(), t.id(), dep, null).andExpect(status().isForbidden());
        fx.move(t.p1(), t.id(), Map.of("type", "CORRECTION", "targetWalletId", w1, "coins", Map.of("po", "1")))
                .andExpect(status().isBadRequest());

        assertThat(fx.balance(w1)).isEqualTo(new Coins(0, 10, 0, 0));
        assertThat(fx.balance(w2)).isEqualTo(new Coins(0, 5, 0, 0));
    }

    @Test
    void TP05_transferenciasEntrePersonajesSegunLaConfiguracion() throws Exception {
        Table t = fx.table();
        long w1 = fx.walletOf(t, t.pc1());
        long w2 = fx.walletOf(t, t.pc2());
        fx.move(t.p1(), t.id(), deposit(w1, Map.of("po", "10"))).andExpect(status().isCreated());

        // Por defecto, apagadas; y solo el director las configura.
        assertThat(fx.summary(t.p1(), t.id()).get("transferTargets")).hasSize(1); // solo el suyo
        fx.move(t.p1(), t.id(), transfer(w1, w2, Map.of("po", "3"))).andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").value("El director no habilitó las transferencias entre personajes"));
        api.patch(base(t.id()) + "/settings", t.p1(), Map.of("playersCanTransfer", true)).andExpect(status().isForbidden());
        api.patch(base(t.id()) + "/settings", t.dm(), Map.of("playersCanTransfer", true)).andExpect(status().isOk());

        assertThat(ids(fx.summary(t.p1(), t.id()).get("transferTargets"), "walletId")).contains(w1, w2);
        fx.move(t.p1(), t.id(), transfer(w1, w2, Map.of("po", "3"))).andExpect(status().isCreated());
        // Lo recibido se ve en el historial de quien recibe.
        assertThat(api.read(api.get(base(t.id()) + "/movements", t.p2())).get(0).get("type").asText()).isEqualTo("TRANSFER");
        // Pero no se transfiere desde un monedero ajeno.
        fx.move(t.p1(), t.id(), transfer(w2, w1, Map.of("po", "1"))).andExpect(status().isForbidden());
        assertThat(fx.balance(w2)).isEqualTo(new Coins(0, 3, 0, 0));
    }

    @Test
    void TP06_fondosCompartidosSegunSusPermisos() throws Exception {
        Table t = fx.table();
        long w1 = fx.walletOf(t, t.pc1());
        long secret = fx.entity(t, Map.of("name", "Caja del director"));
        long fund = fx.entity(t, Map.of("name", "Fondo común", "visibility", "PARTY"));
        fx.move(t.p1(), t.id(), deposit(w1, Map.of("po", "10"))).andExpect(status().isCreated());

        // Un fondo privado no existe para el jugador.
        JsonNode s = fx.summary(t.p1(), t.id());
        assertThat(ids(s.get("entityWallets"), "id")).containsExactly(fund);
        fx.move(t.p1(), t.id(), transfer(w1, secret, Map.of("po", "1"))).andExpect(status().isNotFound());

        // Sin permisos, ni depositar ni retirar.
        fx.move(t.p1(), t.id(), transfer(w1, fund, Map.of("po", "1"))).andExpect(status().isForbidden());
        api.patch(base(t.id()) + "/wallets/" + fund, t.dm(), Map.of("name", "Fondo común", "playersCanDeposit", true))
                .andExpect(status().isOk());
        fx.move(t.p1(), t.id(), transfer(w1, fund, Map.of("po", "4"))).andExpect(status().isCreated());
        fx.move(t.p1(), t.id(), transfer(fund, w1, Map.of("po", "1"))).andExpect(status().isForbidden());
        api.patch(base(t.id()) + "/wallets/" + fund, t.dm(), Map.of("name", "Fondo común", "playersCanWithdraw", true))
                .andExpect(status().isOk());
        fx.move(t.p1(), t.id(), transfer(fund, w1, Map.of("po", "1"))).andExpect(status().isCreated());
        // Ingresar dinero "de la nada" a un fondo es del director.
        fx.move(t.p1(), t.id(), deposit(fund, Map.of("po", "1"))).andExpect(status().isForbidden());
        // Del fondo solo se retira hacia un monedero propio.
        fx.move(t.p1(), t.id(), transfer(fund, fx.walletOf(t, t.pc2()), Map.of("po", "1"))).andExpect(status().isForbidden());

        // El historial del fondo lo ve toda la mesa; su saldo también.
        assertThat(api.read(api.get(base(t.id()) + "/movements?walletId=" + fund, t.p2()))).hasSize(2);
        api.get(base(t.id()) + "/wallets/" + fund, t.p2()).andExpect(status().isOk()).andExpect(jsonPath("$.balance.po").value(3));
        // Crear o editar fondos es del director.
        api.post(base(t.id()) + "/wallets", t.p1(), Map.of("name", "Mío")).andExpect(status().isForbidden());
        api.patch(base(t.id()) + "/wallets/" + fund, t.p1(), Map.of("name", "Mío")).andExpect(status().isForbidden());
        api.post(base(t.id()) + "/wallets/" + fund + "/archive", t.p1(), null).andExpect(status().isForbidden());
    }

    @Test
    void TP07_conLaCampanaArchivadaTodoEsDeSoloLectura() throws Exception {
        Table t = fx.table();
        long w1 = fx.walletOf(t, t.pc1());
        long fund = fx.entity(t, Map.of("name", "Fondo"));
        fx.move(t.dm(), t.id(), deposit(w1, Map.of("po", "5"))).andExpect(status().isCreated());
        jdbc.update("UPDATE campaigns SET active = 0 WHERE id = ?", t.id());

        JsonNode s = fx.summary(t.p1(), t.id());
        assertThat(s.get("readOnly").asBoolean()).isTrue();
        assertThat(find(s.get("characterWallets"), "characterId", t.pc1()).get("canOperate").asBoolean()).isFalse();
        fx.move(t.p1(), t.id(), withdraw(w1, Map.of("po", "1"))).andExpect(status().isConflict());
        fx.move(t.dm(), t.id(), deposit(w1, Map.of("po", "1"))).andExpect(status().isConflict());
        api.patch(base(t.id()) + "/wallets/" + w1 + "/visibility", t.p1(), Map.of("visibility", "PARTY")).andExpect(status().isConflict());
        api.patch(base(t.id()) + "/settings", t.dm(), Map.of("playersCanTransfer", true)).andExpect(status().isConflict());
        api.post(base(t.id()) + "/wallets", t.dm(), Map.of("name", "Otro")).andExpect(status().isConflict());
        api.post(base(t.id()) + "/wallets/" + fund + "/archive", t.dm(), null).andExpect(status().isConflict());
        // El historial se sigue leyendo.
        assertThat(api.read(api.get(base(t.id()) + "/movements", t.p1()))).hasSize(1);
        assertThat(fx.balance(w1)).isEqualTo(new Coins(0, 5, 0, 0));
    }

    @Test
    void TP08_noSeMezclanMonederosDeOtraCampana() throws Exception {
        Table t = fx.table();
        Table other = fx.table();
        long mine = fx.walletOf(t, t.pc1());
        long foreign = fx.walletOf(other, other.pc1());
        fx.move(t.dm(), t.id(), deposit(mine, Map.of("po", "5"))).andExpect(status().isCreated());

        fx.move(t.dm(), t.id(), transfer(mine, foreign, Map.of("po", "1"))).andExpect(status().isNotFound());
        fx.move(t.dm(), t.id(), deposit(foreign, Map.of("po", "1"))).andExpect(status().isNotFound());
        api.get(base(t.id()) + "/wallets/" + foreign, t.dm()).andExpect(status().isNotFound());
        api.get(base(t.id()) + "/movements?walletId=" + foreign, t.dm()).andExpect(status().isNotFound());
        assertThat(fx.balance(foreign)).isEqualTo(Coins.ZERO);
        assertThat(fx.balance(mine)).isEqualTo(new Coins(0, 5, 0, 0));
    }

    @Test
    void TP09_sinSesionOSinSerMiembroNoHayAcceso() throws Exception {
        Table t = fx.table();
        long w1 = fx.walletOf(t, t.pc1());
        TestUser stranger = api.register();

        api.get(base(t.id()), null).andExpect(status().isUnauthorized());
        fx.move(null, t.id(), deposit(w1, Map.of("po", "1"))).andExpect(status().isUnauthorized());
        api.get(base(t.id()), stranger).andExpect(status().isForbidden());
        fx.move(stranger, t.id(), deposit(w1, Map.of("po", "1"))).andExpect(status().isForbidden());
        api.get(base(t.id()) + "/movements", stranger).andExpect(status().isForbidden());
        api.get(base(999_999_999L), t.dm()).andExpect(status().isNotFound());
        // Un extraño que abre la tesorería no crea monederos.
        int before = jdbc.queryForObject("SELECT COUNT(*) FROM wallets", Integer.class);
        Table fresh = fx.table();
        api.get(base(fresh.id()), stranger).andExpect(status().isForbidden());
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM wallets WHERE campaign_id = ?", Integer.class, fresh.id())).isZero();
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM wallets", Integer.class)).isGreaterThanOrEqualTo(before);
    }

    @Test
    void TP10_unPersonajeQuitadoDeLaCampanaDejaSuMonederoCongelado() throws Exception {
        Table t = fx.table();
        long w1 = fx.walletOf(t, t.pc1());
        fx.move(t.dm(), t.id(), deposit(w1, Map.of("po", "5"))).andExpect(status().isCreated());
        api.delete("/api/campaigns/" + t.id() + "/characters/" + t.pc1(), t.dm()).andExpect(status().isNoContent());

        JsonNode dmView = find(fx.summary(t.dm(), t.id()).get("characterWallets"), "characterId", t.pc1());
        assertThat(dmView.get("frozen").asBoolean()).isTrue();
        assertThat(dmView.get("canOperate").asBoolean()).isFalse();
        fx.move(t.dm(), t.id(), deposit(w1, Map.of("po", "1"))).andExpect(status().isConflict());
        fx.move(t.p1(), t.id(), withdraw(w1, Map.of("po", "1"))).andExpect(status().isConflict());
        // Para el resto de la mesa ya no aparece.
        assertThat(find(fx.summary(t.p2(), t.id()).get("characterWallets"), "characterId", t.pc1())).isNull();

        // Al volver a la campaña recupera el mismo monedero, con su saldo.
        api.post("/api/characters/" + t.pc1() + "/campaigns/" + t.id(), t.p1(), null).andExpect(status().isNoContent());
        assertThat(fx.walletOf(t, t.pc1())).isEqualTo(w1);
        fx.move(t.p1(), t.id(), withdraw(w1, Map.of("po", "1"))).andExpect(status().isCreated());
        assertThat(fx.balance(w1)).isEqualTo(new Coins(0, 4, 0, 0));
    }

    @Test
    void TP11_losFlagsDelResumenSiguenElRol() throws Exception {
        Table t = fx.table();
        long fund = fx.entity(t, Map.of("name", "Fondo", "visibility", "PARTY", "playersCanDeposit", true));
        JsonNode p1 = fx.summary(t.p1(), t.id());
        assertThat(p1.get("viewerIsDm").asBoolean()).isFalse();
        JsonNode f = find(p1.get("entityWallets"), "id", fund);
        assertThat(f.get("canManage").asBoolean()).isFalse();
        assertThat(f.get("canOperate").asBoolean()).isFalse();
        assertThat(f.get("canDepositFromMine").asBoolean()).isTrue();
        assertThat(f.get("canWithdrawToMine").asBoolean()).isFalse();
        assertThat(f.get("canSeeHistory").asBoolean()).isTrue();
        assertThat(ids(p1.get("transferTargets"), "walletId")).contains(fund);

        JsonNode dm = fx.summary(t.dm(), t.id());
        JsonNode fd = find(dm.get("entityWallets"), "id", fund);
        assertThat(fd.get("canManage").asBoolean()).isTrue();
        assertThat(fd.get("canOperate").asBoolean()).isTrue();
        assertThat(dm.get("characterWallets")).hasSize(3);
        assertThat(dm.get("transferTargets")).hasSize(4);
    }

    @Test
    void TP12_losMensajesSiguenElIdiomaPedido() throws Exception {
        Table t = fx.table();
        long w1 = fx.walletOf(t, t.pc1());
        api.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                        .post(base(t.id()) + "/movements").header("Idempotency-Key", newKey()).header("Accept-Language", "en"),
                t.p1(), deposit(w1, Map.of("po", "1.005")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Amounts in gp allow up to 2 decimals"));
    }
}
