package ar.utn.tup.goblinmaster.config;

import ar.utn.tup.goblinmaster.support.AbstractIntegrationTest;
import ar.utn.tup.goblinmaster.support.TestApi.TestUser;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataAccessException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Casos DB de docs/testing.md: restricciones de V51 aplicadas por la base, sin pasar por la API.
 * Cada inserción inválida tiene que fallar aunque el código no la hubiera validado. MySQL
 * informa el CHECK violado con el error 3819, que Spring no clasifica: llega como DataAccessException.
 */
class SchemaConstraintsIT extends AbstractIntegrationTest {

    @Test
    void DB01_laIniciativaBaseFueraDeRangoSeRechaza() {
        assertThatThrownBy(() -> jdbc.update(
                "INSERT INTO characters (name, max_hp, base_initiative, is_npc) VALUES ('X', 10, 101, 1)"))
                .isInstanceOf(DataAccessException.class)
                .hasMessageContaining("chk_characters_initiative");
        assertThat(jdbc.update(
                "INSERT INTO characters (name, max_hp, base_initiative, is_npc) VALUES ('X', 10, -100, 1)")).isEqualTo(1);
    }

    @Test
    void DB02_laXpDeUnaSesionTieneTope() throws Exception {
        TestUser owner = api.register();
        long campaignId = api.createCampaign(owner).get("id").asLong();
        assertThatThrownBy(() -> jdbc.update(
                "INSERT INTO session_xp_log (campaign_id, xp_gained, created_by_user_id) VALUES (?, 10000001, ?)",
                campaignId, owner.id()))
                .isInstanceOf(DataAccessException.class)
                .hasMessageContaining("chk_xplog_xp_max");
    }

    @Test
    void DB03_laVersionDeSesionNoPuedeSerNegativa() throws Exception {
        TestUser u = api.register();
        assertThatThrownBy(() -> jdbc.update("UPDATE users SET token_version = -1 WHERE id = ?", u.id()))
                .isInstanceOf(DataAccessException.class)
                .hasMessageContaining("chk_users_token_version");
    }
}
