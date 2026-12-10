package ar.utn.tup.goblinmaster.campaigns;

import ar.utn.tup.goblinmaster.support.AbstractIntegrationTest;
import ar.utn.tup.goblinmaster.support.TestApi.TestUser;
import com.fasterxml.jackson.databind.JsonNode;
import jakarta.persistence.EntityManagerFactory;
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.TestPropertySource;

import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * PF-02 (hallazgo D3): los listados no hacen una consulta por cada fila (N+1).
 * Se cuentan las sentencias SQL con las estadísticas de Hibernate y se compara el mismo listado
 * con pocas y con muchas filas: la cantidad de consultas no tiene que crecer con las filas.
 */
@TestPropertySource(properties = {
        "spring.jpa.properties.hibernate.generate_statistics=true",
        "logging.level.org.hibernate.engine.internal.StatisticalLoggingSessionEventListener=WARN"
})
class QueryCountIT extends AbstractIntegrationTest {

    @Autowired
    EntityManagerFactory emf;

    private long statementsFor(String url, TestUser as) throws Exception {
        Statistics stats = emf.unwrap(SessionFactory.class).getStatistics();
        stats.clear();
        api.get(url, as).andExpect(status().isOk());
        return stats.getPrepareStatementCount();
    }

    @Test
    void PF02_elListadoDeCampanasNoCreceConLaCantidadDeCampanas() throws Exception {
        TestUser owner = api.register();
        List<TestUser> players = new ArrayList<>();
        for (int i = 0; i < 3; i++) players.add(api.register());

        // 2 campañas con 3 jugadores cada una.
        for (int i = 0; i < 2; i++) {
            JsonNode c = api.createCampaign(owner);
            for (TestUser p : players) api.join(p, c);
        }
        long withTwo = statementsFor("/api/campaigns", owner);

        // 8 campañas con 3 jugadores cada una.
        for (int i = 0; i < 6; i++) {
            JsonNode c = api.createCampaign(owner);
            for (TestUser p : players) api.join(p, c);
        }
        long withEight = statementsFor("/api/campaigns", owner);

        assertThat(withEight).as("consultas con 8 campañas (con 2 fueron %d)", withTwo).isEqualTo(withTwo);
    }

    @Test
    void PF02_laListaDeMiembrosNoCreceConLaCantidadDeMiembros() throws Exception {
        TestUser owner = api.register();
        JsonNode c = api.createCampaign(owner);
        String url = "/api/campaigns/" + c.get("id").asLong() + "/members";

        api.join(api.register(), c);
        long withOne = statementsFor(url, owner);
        for (int i = 0; i < 6; i++) api.join(api.register(), c);
        long withSeven = statementsFor(url, owner);

        assertThat(withSeven).as("consultas con 7 jugadores (con 1 fueron %d)", withOne).isEqualTo(withOne);
    }

    @Test
    void PF02_lasRecientesNoCrecenConLaCantidadDeCampanas() throws Exception {
        TestUser owner = api.register();
        for (int i = 0; i < 2; i++) {
            long id = api.createCampaign(owner).get("id").asLong();
            api.join(api.register(), api.read(api.get("/api/campaigns/" + id, owner)));
            api.post("/api/campaigns/" + id + "/opened", owner, null).andExpect(status().isNoContent());
        }
        long withTwo = statementsFor("/api/campaigns/recent?limit=20", owner);
        for (int i = 0; i < 6; i++) {
            long id = api.createCampaign(owner).get("id").asLong();
            api.join(api.register(), api.read(api.get("/api/campaigns/" + id, owner)));
            api.post("/api/campaigns/" + id + "/opened", owner, null).andExpect(status().isNoContent());
        }
        long withEight = statementsFor("/api/campaigns/recent?limit=20", owner);

        assertThat(withEight).as("consultas con 8 recientes (con 2 fueron %d)", withTwo).isEqualTo(withTwo);
    }
}
