package ar.utn.tup.goblinmaster.treasury;

import ar.utn.tup.goblinmaster.support.AbstractIntegrationTest;
import ar.utn.tup.goblinmaster.support.TestApi.TestUser;
import ar.utn.tup.goblinmaster.treasury.TreasuryFixtures.Table;
import ar.utn.tup.goblinmaster.treasury.stream.TreasuryStreamService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.MvcResult;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static ar.utn.tup.goblinmaster.treasury.TreasuryFixtures.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * TS-01..10: tiempo real de la tesorería (SSE). Cada evento llega después del commit y solo con
 * lo que cada suscriptor puede ver. Para comprobar que alguien <i>no</i> recibió algo, después se
 * manda un evento que todos ven (cambiar la configuración) y se mira lo que llegó antes.
 */
class TreasuryStreamIT extends AbstractIntegrationTest {

    @Autowired
    private TreasuryStreamService streams;
    @Autowired
    private ObjectMapper mapper;

    private TreasuryFixtures fx;

    @BeforeEach
    void fixtures() {
        fx = new TreasuryFixtures(api);
    }

    record Event(String name, JsonNode data) {
        List<Long> walletIds() {
            List<Long> ids = new ArrayList<>();
            data.get("walletIds").forEach(n -> ids.add(n.asLong()));
            return ids;
        }

        Long movementId() {
            JsonNode m = data.get("movementId");
            return m == null || m.isNull() ? null : m.asLong();
        }
    }

    private MvcResult open(TestUser as, long campaignId) throws Exception {
        return api.get(base(campaignId) + "/stream", as)
                .andExpect(request().asyncStarted())
                .andExpect(header().string("X-Accel-Buffering", "no"))
                // Sin no-transform, el proxy de Next lo comprime y retiene los eventos.
                .andExpect(header().string("Cache-Control", org.hamcrest.Matchers.containsString("no-transform")))
                .andReturn();
    }

    /** Los eventos recibidos hasta ahora (sin los latidos). */
    private List<Event> events(MvcResult stream) throws Exception {
        List<Event> out = new ArrayList<>();
        for (String block : stream.getResponse().getContentAsString().split("\n\n")) {
            String name = null;
            String data = null;
            for (String line : block.split("\n")) {
                if (line.startsWith("event:")) name = line.substring(6);
                if (line.startsWith("data:")) data = line.substring(5);
            }
            if (name != null) out.add(new Event(name, mapper.readTree(data)));
        }
        return out;
    }

    /** Espera hasta el evento {@code name} y devuelve todo lo que llegó hasta él, sin el {@code ready}. */
    private List<Event> until(MvcResult stream, String name) throws Exception {
        await().atMost(Duration.ofSeconds(10)).until(() -> events(stream).stream().anyMatch(e -> e.name().equals(name)));
        List<Event> all = events(stream);
        return all.subList(1, all.size());
    }

    private Event only(List<Event> events, String name) {
        List<Event> found = events.stream().filter(e -> e.name().equals(name)).toList();
        assertThat(found).as("eventos %s", name).hasSize(1);
        return found.get(0);
    }

    /** Un evento que todos ven: marca que lo anterior ya se repartió. */
    private void marker(Table t) throws Exception {
        api.patch(base(t.id()) + "/settings", t.dm(), Map.of("playersCanTransfer", true)).andExpect(status().isOk());
    }

    @Test
    void TS01_soloLosMiembrosSeConectanYReciben_ready() throws Exception {
        Table t = fx.table();
        api.get(base(t.id()) + "/stream", null).andExpect(status().isUnauthorized());
        TestUser stranger = api.register();
        int status = api.get(base(t.id()) + "/stream", stranger).andReturn().getResponse().getStatus();
        assertThat(status).isIn(403, 404);

        MvcResult s = open(t.p1(), t.id());
        await().atMost(Duration.ofSeconds(5)).until(() -> !events(s).isEmpty());
        assertThat(events(s).get(0).name()).isEqualTo("ready");
        assertThat(s.getResponse().getContentAsString()).contains("retry:3000");
        assertThat(s.getResponse().getContentType()).startsWith("text/event-stream");
    }

    @Test
    void TS02_unIngresoLlegaAlDuenioYNoAQuienNoVeElSaldo() throws Exception {
        Table t = fx.table();
        long w1 = fx.walletOf(t, t.pc1());
        MvcResult dm = open(t.dm(), t.id());
        MvcResult p1 = open(t.p1(), t.id());
        MvcResult p2 = open(t.p2(), t.id());

        long id = api.read(fx.move(t.dm(), t.id(), deposit(w1, Map.of("po", "5"))).andExpect(status().isCreated())).get("id").asLong();
        marker(t);

        Event mine = only(until(p1, "settings"), "movement");
        assertThat(mine.walletIds()).containsExactly(w1);
        assertThat(mine.movementId()).isEqualTo(id);
        assertThat(only(until(dm, "settings"), "movement").movementId()).isEqualTo(id);
        // El saldo de Brena es privado: Tobías no se entera.
        assertThat(until(p2, "settings")).extracting(Event::name).containsExactly("settings");
    }

    @Test
    void TS03_unRoboOcultoAvisaElCambioDeSaldoSinElMovimientoNiElLadron() throws Exception {
        Table t = fx.table();
        long w1 = fx.walletOf(t, t.pc1());
        long npc = fx.walletOf(t, t.npc());
        fx.move(t.dm(), t.id(), deposit(w1, Map.of("po", "10"))).andExpect(status().isCreated());
        MvcResult dm = open(t.dm(), t.id());
        MvcResult p1 = open(t.p1(), t.id());

        long id = api.read(fx.move(t.dm(), t.id(), Map.of("type", "THEFT", "sourceWalletId", w1, "targetWalletId", npc,
                "coins", Map.of("po", "2"))).andExpect(status().isCreated())).get("id").asLong();
        marker(t);

        Event victim = only(until(p1, "settings"), "movement");
        assertThat(victim.walletIds()).containsExactly(w1);
        assertThat(victim.movementId()).isNull();
        Event director = only(until(dm, "settings"), "movement");
        assertThat(director.walletIds()).containsExactlyInAnyOrder(w1, npc);
        assertThat(director.movementId()).isEqualTo(id);

        // Al revelarlo, el jugador recibe el movimiento.
        MvcResult again = open(t.p1(), t.id());
        api.post(base(t.id()) + "/movements/" + id + "/reveal", t.dm(), null).andExpect(status().isOk());
        Event reveal = only(until(again, "reveal"), "reveal");
        assertThat(reveal.movementId()).isEqualTo(id);
        assertThat(reveal.walletIds()).containsExactly(w1); // el PNJ sigue oculto
    }

    @Test
    void TS04_unMovimientoEntreMonederosQueElJugadorNoVeNoLeLlega() throws Exception {
        Table t = fx.table();
        long npc = fx.walletOf(t, t.npc());
        long secret = fx.entity(t, Map.of("name", "Cofre del director"));
        MvcResult p1 = open(t.p1(), t.id());

        fx.move(t.dm(), t.id(), deposit(npc, Map.of("po", "3"))).andExpect(status().isCreated());
        fx.move(t.dm(), t.id(), transfer(npc, secret, Map.of("po", "1"))).andExpect(status().isCreated());
        marker(t);

        // Solo el aviso de que se creó el fondo (sin ids: es privado) y la configuración.
        List<Event> got = until(p1, "settings");
        assertThat(got).extracting(Event::name).doesNotContain("movement");
        assertThat(got).filteredOn(e -> e.name().equals("wallet")).allSatisfy(e -> assertThat(e.walletIds()).isEmpty());
    }

    @Test
    void TS05_unaOperacionRechazadaOUnaRepetidaNoAvisanNada() throws Exception {
        Table t = fx.table();
        long w1 = fx.walletOf(t, t.pc1());
        MvcResult p1 = open(t.p1(), t.id());

        fx.move(t.dm(), t.id(), withdraw(w1, Map.of("po", "1"))).andExpect(status().isConflict()); // sin fondos
        String key = newKey();
        fx.move(t.dm(), t.id(), deposit(w1, Map.of("po", "1")), key).andExpect(status().isCreated());
        fx.move(t.dm(), t.id(), deposit(w1, Map.of("po", "1")), key).andExpect(status().isOk()); // repetida
        marker(t);

        assertThat(until(p1, "settings")).extracting(Event::name).containsExactly("movement", "settings");
    }

    @Test
    void TS06_cambiosDeMonederosYDeVisibilidadDeUnPnjAvisan() throws Exception {
        Table t = fx.table();
        long fund = fx.entity(t, Map.of("name", "Fondo común", "visibility", "PARTY"));
        MvcResult p1 = open(t.p1(), t.id());

        api.post(base(t.id()) + "/wallets/" + fund + "/archive", t.dm(), null).andExpect(status().isOk());
        api.patch("/api/campaigns/" + t.id() + "/characters/" + t.npc() + "/visibility", t.dm(),
                Map.of("visibleToPlayers", true)).andExpect(status().isNoContent());
        marker(t);

        List<Event> wallets = until(p1, "settings").stream().filter(e -> e.name().equals("wallet")).toList();
        assertThat(wallets).hasSize(2);
        assertThat(wallets.get(0).walletIds()).isEmpty(); // archivado: ya no está en su lista
    }

    @Test
    void TS07_quienDejaLaCampaniaDejaDeRecibir() throws Exception {
        Table t = fx.table();
        long fund = fx.entity(t, Map.of("name", "Fondo común", "visibility", "PARTY"));
        MvcResult p2 = open(t.p2(), t.id());
        await().atMost(Duration.ofSeconds(5)).until(() -> streams.subscriberCount(t.id()) == 1);

        api.post("/api/campaigns/" + t.id() + "/leave", t.p2(), null).andExpect(status().isNoContent());
        await().atMost(Duration.ofSeconds(10)).until(() -> streams.subscriberCount(t.id()) == 0);

        fx.move(t.dm(), t.id(), deposit(fund, Map.of("po", "1"))).andExpect(status().isCreated());
        assertThat(events(p2)).extracting(Event::name).containsExactly("ready");
    }

    @Test
    void TS08_conDemasiadasConexionesSeCierranLasMasViejas() throws Exception {
        Table t = fx.table();
        List<MvcResult> tabs = new ArrayList<>();
        for (int i = 0; i < 7; i++) {
            tabs.add(open(t.p1(), t.id()));
        }
        assertThat(streams.subscriberCount(t.id())).isEqualTo(5);
        long w1 = fx.walletOf(t, t.pc1());
        fx.move(t.dm(), t.id(), deposit(w1, Map.of("po", "1"))).andExpect(status().isCreated());
        until(tabs.get(6), "movement");
        assertThat(events(tabs.get(0))).extracting(Event::name).containsExactly("ready");
    }

    @Test
    void TS09_unaCorreccionDeUnRoboOcultoTampocoMandaElMovimiento() throws Exception {
        Table t = fx.table();
        long w1 = fx.walletOf(t, t.pc1());
        fx.move(t.dm(), t.id(), deposit(w1, Map.of("po", "10"))).andExpect(status().isCreated());
        long theft = api.read(fx.move(t.dm(), t.id(), Map.of("type", "THEFT", "sourceWalletId", w1,
                "coins", Map.of("po", "2"))).andExpect(status().isCreated())).get("id").asLong();
        MvcResult p1 = open(t.p1(), t.id());

        fx.correct(t.dm(), t.id(), theft, null).andExpect(status().isCreated());
        marker(t);

        Event back = only(until(p1, "settings"), "movement");
        assertThat(back.walletIds()).containsExactly(w1);
        assertThat(back.movementId()).isNull();
    }

    @Test
    void TS10_elFondoDelGrupoAvisaATodosConElMovimiento() throws Exception {
        Table t = fx.table();
        long fund = fx.entity(t, Map.of("name", "Fondo común", "visibility", "PARTY"));
        MvcResult p2 = open(t.p2(), t.id());

        long id = api.read(fx.move(t.dm(), t.id(), deposit(fund, Map.of("po", "4"))).andExpect(status().isCreated())).get("id").asLong();

        Event e = only(until(p2, "movement"), "movement");
        assertThat(e.walletIds()).containsExactly(fund);
        assertThat(e.movementId()).isEqualTo(id);
    }
}
