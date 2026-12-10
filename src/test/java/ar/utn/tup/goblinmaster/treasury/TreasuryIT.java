package ar.utn.tup.goblinmaster.treasury;

import ar.utn.tup.goblinmaster.support.AbstractIntegrationTest;
import ar.utn.tup.goblinmaster.treasury.TreasuryFixtures.Table;
import ar.utn.tup.goblinmaster.treasury.money.Coins;
import ar.utn.tup.goblinmaster.treasury.money.MoneyLimits;
import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.Map;

import static ar.utn.tup.goblinmaster.treasury.TreasuryFixtures.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** TR-01..14: operaciones de la tesorería, atomicidad, correcciones, idempotencia e historial. */
class TreasuryIT extends AbstractIntegrationTest {

    private TreasuryFixtures fx;

    @BeforeEach
    void fixtures() {
        fx = new TreasuryFixtures(api);
    }

    private int walletCount(long campaignId) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM wallets WHERE campaign_id = ?", Integer.class, campaignId);
    }

    @Test
    void TR01_losMonederosDePersonajeSeCreanAlAbrirLaTesoreriaUnaSolaVez() throws Exception {
        Table t = fx.table();
        assertThat(walletCount(t.id())).isZero();
        fx.summary(t.dm(), t.id());
        fx.summary(t.p1(), t.id());
        fx.summary(t.dm(), t.id());
        assertThat(walletCount(t.id())).isEqualTo(3);

        // Un personaje que se suma después recibe su monedero la próxima vez que se abre.
        fx.character(t.dm(), t.id(), Map.of("isNpc", true, "name", "Herrera"));
        JsonNode s = fx.summary(t.dm(), t.id());
        assertThat(s.get("characterWallets")).hasSize(4);
        assertThat(walletCount(t.id())).isEqualTo(4);
        assertThat(s.get("viewerIsDm").asBoolean()).isTrue();
        assertThat(s.get("visibleTotal").get("totalCp").asLong()).isZero();
    }

    @Test
    void TR02_unIngresoConDecimalesBajaElRestoALaMonedaMenor() throws Exception {
        Table t = fx.table();
        long w = fx.walletOf(t, t.pc1());
        fx.move(t.dm(), t.id(), deposit(w, Map.of("po", "175,5")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.type").value("DEPOSIT"))
                .andExpect(jsonPath("$.amountCp").value(17550))
                .andExpect(jsonPath("$.requested.po").value(175))
                .andExpect(jsonPath("$.requested.pp").value(5))
                .andExpect(jsonPath("$.entries[0].balanceAfter.po").value(175))
                .andExpect(jsonPath("$.actorUsername").value(t.dm().username()));
        assertThat(fx.balance(w)).isEqualTo(new Coins(0, 175, 5, 0));

        // 15 PP siguen siendo 15 PP: no se agrupan en oro.
        fx.move(t.dm(), t.id(), deposit(w, Map.of("pp", "15"))).andExpect(status().isCreated());
        assertThat(fx.balance(w)).isEqualTo(new Coins(0, 175, 20, 0));
        fx.assertLedgerMatches(w);
    }

    @Test
    void TR03_unRetiroSinLaMonedaPedidaDaVuelto() throws Exception {
        Table t = fx.table();
        long w = fx.walletOf(t, t.pc1());
        fx.move(t.dm(), t.id(), deposit(w, Map.of("po", "3"))).andExpect(status().isCreated());
        fx.move(t.p1(), t.id(), withdraw(w, Map.of("pp", "15")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.entries[0].delta.po").value(-2))
                .andExpect(jsonPath("$.entries[0].delta.pp").value(5))
                .andExpect(jsonPath("$.entries[0].delta.totalCp").value(-150));
        assertThat(fx.balance(w)).isEqualTo(new Coins(0, 1, 5, 0));
        fx.assertLedgerMatches(w);
    }

    @Test
    void TR04_sinFondosSuficientesNoCambiaNada() throws Exception {
        Table t = fx.table();
        long w = fx.walletOf(t, t.pc1());
        fx.move(t.dm(), t.id(), deposit(w, Map.of("po", "3"))).andExpect(status().isCreated());
        int before = fx.movementCount(t.id());
        fx.move(t.p1(), t.id(), withdraw(w, Map.of("po", "3", "pc", "1")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("No hay dinero suficiente en el monedero"));
        assertThat(fx.balance(w)).isEqualTo(new Coins(0, 3, 0, 0));
        assertThat(fx.movementCount(t.id())).isEqualTo(before);
    }

    @Test
    void TR05_transferenciasEntrePersonajesYConFondos() throws Exception {
        Table t = fx.table();
        long a = fx.walletOf(t, t.pc1());
        long b = fx.walletOf(t, t.pc2());
        long fund = fx.entity(t, Map.of("name", "Fondo común", "visibility", "PARTY"));
        fx.move(t.dm(), t.id(), deposit(a, Map.of("pt", "1"))).andExpect(status().isCreated());

        // El origen paga con vuelto (rompe el PT) y el destino recibe exactamente lo pedido.
        JsonNode tr = api.read(fx.move(t.dm(), t.id(), transfer(a, b, Map.of("po", "2.5"))).andExpect(status().isCreated()));
        assertThat(tr.get("entries")).hasSize(2);
        assertThat(fx.balance(a)).isEqualTo(new Coins(0, 7, 5, 0));
        assertThat(fx.balance(b)).isEqualTo(new Coins(0, 2, 5, 0));

        fx.move(t.dm(), t.id(), transfer(b, fund, Map.of("po", "2"))).andExpect(status().isCreated());
        fx.move(t.dm(), t.id(), transfer(fund, a, Map.of("pp", "5"))).andExpect(status().isCreated());
        assertThat(fx.balance(fund)).isEqualTo(new Coins(0, 1, 5, 0));
        assertThat(fx.balance(a)).isEqualTo(new Coins(0, 7, 10, 0));
        // El valor total se conserva: 1 PT = 1000 PC.
        assertThat(fx.balance(a).toCopper() + fx.balance(b).toCopper() + fx.balance(fund).toCopper()).isEqualTo(1000);
        for (long w : new long[]{a, b, fund}) fx.assertLedgerMatches(w);

        // Una transferencia a sí mismo no existe.
        fx.move(t.dm(), t.id(), transfer(a, a, Map.of("po", "1"))).andExpect(status().isBadRequest());
    }

    @Test
    void TR06_unaTransferenciaQueFallaNoTocaNingunSaldo() throws Exception {
        Table t = fx.table();
        long a = fx.walletOf(t, t.pc1());
        long b = fx.walletOf(t, t.pc2());
        fx.move(t.dm(), t.id(), deposit(a, Map.of("po", "5"))).andExpect(status().isCreated());
        // El destino ya está en el tope de cobre: el origen podría pagar, pero el destino no puede recibir.
        fx.move(t.dm(), t.id(), deposit(b, Map.of("pc", String.valueOf(MoneyLimits.MAX_COINS)))).andExpect(status().isCreated());
        int before = fx.movementCount(t.id());

        fx.move(t.dm(), t.id(), transfer(a, b, Map.of("pc", "1"))).andExpect(status().isBadRequest());
        assertThat(fx.balance(a)).isEqualTo(new Coins(0, 5, 0, 0));
        assertThat(fx.balance(b)).isEqualTo(new Coins(0, 0, 0, MoneyLimits.MAX_COINS));
        assertThat(fx.movementCount(t.id())).isEqualTo(before);

        // Y sin fondos en el origen, tampoco cambia el destino.
        fx.move(t.dm(), t.id(), transfer(a, fx.walletOf(t, t.npc()), Map.of("po", "6"))).andExpect(status().isConflict());
        assertThat(fx.balance(a)).isEqualTo(new Coins(0, 5, 0, 0));
        assertThat(fx.balance(fx.walletOf(t, t.npc()))).isEqualTo(Coins.ZERO);
    }

    @Test
    void TR07_cambioDeMonedasEnLosDosSentidos() throws Exception {
        Table t = fx.table();
        long w = fx.walletOf(t, t.pc1());
        fx.move(t.dm(), t.id(), deposit(w, Map.of("po", "7", "pc", "2345"))).andExpect(status().isCreated());

        fx.move(t.p1(), t.id(), Map.of("type", "EXCHANGE", "sourceWalletId", w, "exchangeFrom", "PO", "exchangeTo", "PC"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.exchangeFrom").value("PO"))
                .andExpect(jsonPath("$.exchangeTo").value("PC"))
                .andExpect(jsonPath("$.requested.po").value(7))
                .andExpect(jsonPath("$.entries[0].delta.totalCp").value(0));
        assertThat(fx.balance(w)).isEqualTo(new Coins(0, 0, 0, 3045));

        fx.move(t.p1(), t.id(), Map.of("type", "EXCHANGE", "sourceWalletId", w, "exchangeFrom", "PC", "exchangeTo", "PT"))
                .andExpect(status().isCreated());
        assertThat(fx.balance(w)).isEqualTo(new Coins(3, 0, 0, 45));

        fx.move(t.p1(), t.id(), Map.of("type", "EXCHANGE", "sourceWalletId", w, "exchangeFrom", "PT", "exchangeTo", "PO",
                "exchangeAmount", "1")).andExpect(status().isCreated());
        assertThat(fx.balance(w)).isEqualTo(new Coins(2, 10, 0, 45));

        fx.move(t.p1(), t.id(), Map.of("type", "EXCHANGE", "sourceWalletId", w, "exchangeFrom", "PC", "exchangeTo", "PT"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Hacen falta al menos 1.000 PC para recibir 1 PT"));
        fx.move(t.p1(), t.id(), Map.of("type", "EXCHANGE", "sourceWalletId", w, "exchangeFrom", "PO"))
                .andExpect(status().isBadRequest());
        fx.assertLedgerMatches(w);
    }

    @Test
    void TR08_ajustesDelDirector() throws Exception {
        Table t = fx.table();
        long w = fx.walletOf(t, t.npc());
        fx.move(t.dm(), t.id(), Map.of("type", "ADJUSTMENT", "targetWalletId", w, "coins", Map.of("pt", "2"),
                "description", "Inventario inicial")).andExpect(status().isCreated())
                .andExpect(jsonPath("$.description").value("Inventario inicial"));
        fx.move(t.dm(), t.id(), Map.of("type", "ADJUSTMENT", "sourceWalletId", w, "coins", Map.of("po", "5")))
                .andExpect(status().isCreated());
        assertThat(fx.balance(w)).isEqualTo(new Coins(1, 5, 0, 0));
        // Con los dos monederos no es un ajuste.
        fx.move(t.dm(), t.id(), Map.of("type", "ADJUSTMENT", "sourceWalletId", w, "targetWalletId", fx.walletOf(t, t.pc1()),
                "coins", Map.of("po", "1"))).andExpect(status().isBadRequest());
    }

    @Test
    void TR09_correccionesConMovimientosCompensatorios() throws Exception {
        Table t = fx.table();
        long a = fx.walletOf(t, t.pc1());
        long b = fx.walletOf(t, t.pc2());
        fx.move(t.dm(), t.id(), deposit(a, Map.of("po", "10"))).andExpect(status().isCreated());
        long tr = api.read(fx.move(t.dm(), t.id(), transfer(a, b, Map.of("po", "4"))).andExpect(status().isCreated()))
                .get("id").asLong();

        JsonNode fix = api.read(fx.correct(t.dm(), t.id(), tr, "Era para otro personaje").andExpect(status().isCreated()));
        assertThat(fix.get("type").asText()).isEqualTo("CORRECTION");
        assertThat(fix.get("correctsMovementId").asLong()).isEqualTo(tr);
        assertThat(fix.get("source").get("walletId").asLong()).isEqualTo(b);
        assertThat(fix.get("target").get("walletId").asLong()).isEqualTo(a);
        assertThat(fx.balance(a)).isEqualTo(new Coins(0, 10, 0, 0));
        assertThat(fx.balance(b)).isEqualTo(Coins.ZERO);

        // El original sigue en el historial, marcado como corregido; no se edita ni se borra.
        JsonNode history = api.read(api.get(base(t.id()) + "/movements?type=TRANSFER", t.dm()).andExpect(status().isOk()));
        assertThat(history.get(0).get("id").asLong()).isEqualTo(tr);
        assertThat(history.get(0).get("correctedByMovementId").asLong()).isEqualTo(fix.get("id").asLong());
        assertThat(history.get(0).get("canCorrect").asBoolean()).isFalse();

        fx.correct(t.dm(), t.id(), tr, null).andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("Ese movimiento ya tiene una corrección"));
        fx.correct(t.dm(), t.id(), fix.get("id").asLong(), null).andExpect(status().isConflict());

        // Un cambio de monedas no se corrige.
        long ex = api.read(fx.move(t.dm(), t.id(), Map.of("type", "EXCHANGE", "sourceWalletId", a, "exchangeFrom", "PO",
                "exchangeTo", "PP", "exchangeAmount", "1")).andExpect(status().isCreated())).get("id").asLong();
        fx.correct(t.dm(), t.id(), ex, null).andExpect(status().isConflict());

        // Si el dinero ya se gastó, la corrección no puede dejar un saldo negativo.
        long dep = api.read(fx.move(t.dm(), t.id(), deposit(b, Map.of("po", "3"))).andExpect(status().isCreated())).get("id").asLong();
        fx.move(t.p2(), t.id(), withdraw(b, Map.of("po", "3"))).andExpect(status().isCreated());
        fx.correct(t.dm(), t.id(), dep, null).andExpect(status().isConflict());

        fx.correct(t.dm(), t.id(), 999_999_999L, null).andExpect(status().isNotFound());
        for (long w : new long[]{a, b}) fx.assertLedgerMatches(w);
    }

    @Test
    void TR10_idempotenciaLaMismaClaveNoDuplica() throws Exception {
        Table t = fx.table();
        long w = fx.walletOf(t, t.pc1());
        String key = newKey();
        long first = api.read(fx.move(t.dm(), t.id(), deposit(w, Map.of("po", "5")), key).andExpect(status().isCreated()))
                .get("id").asLong();
        fx.move(t.dm(), t.id(), deposit(w, Map.of("po", "5")), key)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(first));
        assertThat(fx.balance(w)).isEqualTo(new Coins(0, 5, 0, 0));
        assertThat(fx.movementCount(t.id())).isEqualTo(1);

        fx.move(t.dm(), t.id(), deposit(w, Map.of("po", "6")), key).andExpect(status().isConflict());
        fx.move(t.dm(), t.id(), deposit(w, Map.of("po", "5")), null)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message", containsString("identificador de la operación")));
        fx.move(t.dm(), t.id(), deposit(w, Map.of("po", "5")), "corta").andExpect(status().isBadRequest());
        // La clave es por usuario: otro puede usar la misma sin chocar.
        fx.move(t.p1(), t.id(), deposit(w, Map.of("po", "5")), key).andExpect(status().isCreated());
        assertThat(fx.movementCount(t.id())).isEqualTo(2);
    }

    @Test
    void TR11_laVistaPreviaCalculaSinGuardar() throws Exception {
        Table t = fx.table();
        long w = fx.walletOf(t, t.pc1());
        fx.move(t.dm(), t.id(), deposit(w, Map.of("po", "1"))).andExpect(status().isCreated());
        int before = fx.movementCount(t.id());

        api.post(base(t.id()) + "/movements/preview", t.p1(), withdraw(w, Map.of("pc", "5")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.requested.pc").value(5))
                .andExpect(jsonPath("$.wallets[0].before.po").value(1))
                .andExpect(jsonPath("$.wallets[0].after.pp").value(9))
                .andExpect(jsonPath("$.wallets[0].after.pc").value(5));
        api.post(base(t.id()) + "/movements/preview", t.p1(), withdraw(w, Map.of("po", "2")))
                .andExpect(status().isConflict());
        api.post(base(t.id()) + "/movements/preview", t.p1(), deposit(w, Map.of("pp", "1,55")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Las cantidades en PP admiten hasta 1 decimales"));
        assertThat(fx.balance(w)).isEqualTo(new Coins(0, 1, 0, 0));
        assertThat(fx.movementCount(t.id())).isEqualTo(before);
    }

    @Test
    void TR12_historialConFiltrosYPaginacion() throws Exception {
        Table t = fx.table();
        long a = fx.walletOf(t, t.pc1());
        long b = fx.walletOf(t, t.pc2());
        for (int i = 1; i <= 5; i++) {
            fx.move(t.dm(), t.id(), deposit(a, Map.of("pc", String.valueOf(i)))).andExpect(status().isCreated());
        }
        fx.move(t.dm(), t.id(), transfer(a, b, Map.of("pc", "3"))).andExpect(status().isCreated());
        fx.move(t.dm(), t.id(), deposit(b, Map.of("pc", "1"))).andExpect(status().isCreated());

        String url = base(t.id()) + "/movements";
        assertThat(api.read(api.get(url, t.dm()))).hasSize(7);
        assertThat(api.read(api.get(url + "?type=DEPOSIT", t.dm()))).hasSize(6);
        assertThat(api.read(api.get(url + "?walletId=" + b, t.dm()))).hasSize(2);
        assertThat(api.read(api.get(url + "?characterId=" + t.pc1(), t.dm()))).hasSize(6);

        JsonNode page1 = api.read(api.get(url + "?limit=3", t.dm()));
        assertThat(page1).hasSize(3);
        long last = page1.get(2).get("id").asLong();
        JsonNode page2 = api.read(api.get(url + "?limit=3&before=" + last, t.dm()));
        assertThat(page2).hasSize(3);
        assertThat(page2.get(0).get("id").asLong()).isLessThan(last);

        String future = java.time.Instant.now().plusSeconds(3600).toString();
        assertThat(api.read(api.get(url + "?from=" + future, t.dm()))).isEmpty();
        api.get(url + "?from=" + future + "&to=" + future, t.dm()).andExpect(status().isBadRequest());
        api.get(url + "?limit=51", t.dm()).andExpect(status().isBadRequest());
        api.get(url + "?type=NOPE", t.dm()).andExpect(status().isBadRequest());
    }

    @Test
    void TR13_elHistorialNoSeEditaNiSeBorra() throws Exception {
        Table t = fx.table();
        long w = fx.walletOf(t, t.pc1());
        long id = api.read(fx.move(t.dm(), t.id(), deposit(w, Map.of("po", "5"))).andExpect(status().isCreated()))
                .get("id").asLong();
        String url = base(t.id()) + "/movements/" + id;
        for (var req : new org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder[]{
                MockMvcRequestBuilders.delete(url), MockMvcRequestBuilders.put(url), MockMvcRequestBuilders.patch(url)}) {
            int code = api.perform(req, t.dm(), Map.of("description", "x")).andReturn().getResponse().getStatus();
            assertThat(code).isIn(404, 405);
        }
        api.delete(base(t.id()) + "/movements", t.dm()).andExpect(status().isMethodNotAllowed());
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM wallet_movements WHERE id = ?", Integer.class, id)).isOne();

        // El repositorio del historial no tiene ningún método para editar ni borrar.
        Method[] methods = WalletMovementRepository.class.getMethods();
        assertThat(Arrays.stream(methods).map(Method::getName))
                .noneMatch(n -> n.startsWith("delete") || n.startsWith("update") || n.startsWith("saveAll"));
        assertThat(WalletMovement.class.isAnnotationPresent(org.hibernate.annotations.Immutable.class)).isTrue();
        assertThat(WalletMovementEntry.class.isAnnotationPresent(org.hibernate.annotations.Immutable.class)).isTrue();
        fx.assertLedgerMatches(w);
    }

    @Test
    void TR14_fondosCompartidosAltaEdicionYArchivo() throws Exception {
        Table t = fx.table();
        long fund = fx.entity(t, Map.of("name", "Cofre de la compañía", "description", "Lo que sobra de cada aventura"));
        JsonNode s = fx.summary(t.dm(), t.id());
        assertThat(s.get("entityWallets")).hasSize(1);
        assertThat(s.get("entityWallets").get(0).get("visibility").asText()).isEqualTo("PRIVATE");

        api.patch(base(t.id()) + "/wallets/" + fund, t.dm(), Map.of("name", "Tesoro del gremio", "visibility", "PARTY",
                "playersCanDeposit", true)).andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Tesoro del gremio"))
                .andExpect(jsonPath("$.playersCanDeposit").value(true))
                .andExpect(jsonPath("$.playersCanWithdraw").value(false));
        fx.move(t.dm(), t.id(), deposit(fund, Map.of("po", "100"))).andExpect(status().isCreated());

        api.post(base(t.id()) + "/wallets/" + fund + "/archive", t.dm(), null).andExpect(status().isOk())
                .andExpect(jsonPath("$.frozen").value(true));
        fx.move(t.dm(), t.id(), deposit(fund, Map.of("po", "1"))).andExpect(status().isConflict());
        assertThat(fx.balance(fund)).isEqualTo(new Coins(0, 100, 0, 0));
        api.post(base(t.id()) + "/wallets/" + fund + "/restore", t.dm(), null).andExpect(status().isOk());
        fx.move(t.dm(), t.id(), deposit(fund, Map.of("po", "1"))).andExpect(status().isCreated());

        // Un monedero de personaje no se edita como fondo.
        api.post(base(t.id()) + "/wallets/" + fx.walletOf(t, t.pc1()) + "/archive", t.dm(), null)
                .andExpect(status().isBadRequest());
        api.post(base(t.id()) + "/wallets", t.dm(), Map.of("name", " ")).andExpect(status().isBadRequest());
    }
}
