package ar.utn.tup.goblinmaster.treasury;

import ar.utn.tup.goblinmaster.support.AbstractIntegrationTest;
import ar.utn.tup.goblinmaster.treasury.TreasuryFixtures.Table;
import ar.utn.tup.goblinmaster.treasury.money.Coins;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static ar.utn.tup.goblinmaster.treasury.TreasuryFixtures.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * TC-01..03: operaciones simultáneas. Los monederos se bloquean en orden de id, así que no se
 * pierden actualizaciones, ningún saldo queda negativo y no hay deadlocks.
 */
class TreasuryConcurrencyIT extends AbstractIntegrationTest {

    private static final int THREADS = 16;

    private TreasuryFixtures fx;

    @BeforeEach
    void fixtures() {
        fx = new TreasuryFixtures(api);
    }

    /** Corre todas las tareas a la vez (largan juntas) y devuelve los códigos HTTP. */
    private List<Integer> runTogether(List<Callable<Integer>> tasks) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(THREADS);
        CountDownLatch start = new CountDownLatch(1);
        try {
            List<Future<Integer>> futures = new ArrayList<>();
            for (Callable<Integer> task : tasks) {
                futures.add(pool.submit(() -> {
                    start.await();
                    return task.call();
                }));
            }
            start.countDown();
            List<Integer> codes = new ArrayList<>();
            for (Future<Integer> f : futures) {
                codes.add(f.get(2, TimeUnit.MINUTES));
            }
            return codes;
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void TC01_doscientosRetirosContraCienMonedasNuncaDejanSaldoNegativo() throws Exception {
        Table t = fx.table();
        long w = fx.walletOf(t, t.pc1());
        fx.move(t.dm(), t.id(), deposit(w, Map.of("po", "100"))).andExpect(status().isCreated());

        List<Callable<Integer>> tasks = new ArrayList<>();
        for (int i = 0; i < 200; i++) {
            tasks.add(() -> fx.move(t.p1(), t.id(), withdraw(w, Map.of("po", "1"))).andReturn().getResponse().getStatus());
        }
        List<Integer> codes = runTogether(tasks);

        assertThat(codes.stream().filter(c -> c == 201).count()).isEqualTo(100);
        assertThat(codes.stream().filter(c -> c == 409).count()).isEqualTo(100);
        assertThat(fx.balance(w)).isEqualTo(Coins.ZERO);
        assertThat(fx.movementCount(t.id())).isEqualTo(101);
        fx.assertLedgerMatches(w);
    }

    @Test
    void TC02_transferenciasCruzadasSimultaneasSinDeadlocksYConElTotalIntacto() throws Exception {
        Table t = fx.table();
        long a = fx.walletOf(t, t.pc1());
        long b = fx.walletOf(t, t.pc2());
        fx.move(t.dm(), t.id(), deposit(a, Map.of("po", "50"))).andExpect(status().isCreated());
        fx.move(t.dm(), t.id(), deposit(b, Map.of("po", "50"))).andExpect(status().isCreated());

        List<Callable<Integer>> tasks = new ArrayList<>();
        for (int i = 0; i < 100; i++) {
            long from = i % 2 == 0 ? a : b;
            long to = i % 2 == 0 ? b : a;
            tasks.add(() -> fx.move(t.dm(), t.id(), transfer(from, to, Map.of("po", "1"))).andReturn().getResponse().getStatus());
        }
        List<Integer> codes = runTogether(tasks);

        // Con 50 de cada lado y 50 en cada sentido, ningún orden deja a uno sin fondos: todas pasan.
        assertThat(codes).allMatch(c -> c == 201);
        assertThat(fx.balance(a).toCopper() + fx.balance(b).toCopper()).isEqualTo(100 * 100);
        assertThat(fx.balance(a)).isEqualTo(new Coins(0, 50, 0, 0));
        fx.assertLedgerMatches(a);
        fx.assertLedgerMatches(b);
    }

    @Test
    void TC03_laMismaClaveEnviadaDiezVecesALaVezRegistraUnSoloMovimiento() throws Exception {
        Table t = fx.table();
        long w = fx.walletOf(t, t.pc1());
        String key = newKey();

        List<Callable<Integer>> tasks = new ArrayList<>();
        for (int i = 0; i < 10; i++) {
            tasks.add(() -> fx.move(t.p1(), t.id(), deposit(w, Map.of("po", "7")), key).andReturn().getResponse().getStatus());
        }
        List<Integer> codes = runTogether(tasks);

        assertThat(codes.stream().filter(c -> c == 201).count()).isEqualTo(1);
        assertThat(codes).allMatch(c -> c == 201 || c == 200);
        assertThat(fx.movementCount(t.id())).isEqualTo(1);
        assertThat(fx.balance(w)).isEqualTo(new Coins(0, 7, 0, 0));
    }
}
