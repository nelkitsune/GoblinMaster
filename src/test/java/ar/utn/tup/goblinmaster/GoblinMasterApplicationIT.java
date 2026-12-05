package ar.utn.tup.goblinmaster;

import ar.utn.tup.goblinmaster.support.AbstractIntegrationTest;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import static org.assertj.core.api.Assertions.assertThat;

/** Instalación limpia: todas las migraciones se aplican sobre una base vacía y el contexto arranca. */
class GoblinMasterApplicationIT extends AbstractIntegrationTest {

    @Autowired
    Flyway flyway;

    @Test
    void contextLoadsAndAllMigrationsApplyOnEmptyDatabase() {
        var info = flyway.info();
        assertThat(info.pending()).isEmpty();
        assertThat(info.applied()).allMatch(m -> m.getState().isApplied() && !m.getState().isFailed());
        // La versión actual es la de la última migración del proyecto.
        var latest = java.util.Arrays.stream(info.all()).map(m -> m.getVersion()).max(java.util.Comparator.naturalOrder()).orElseThrow();
        assertThat(info.current().getVersion()).isEqualTo(latest);
    }
}
