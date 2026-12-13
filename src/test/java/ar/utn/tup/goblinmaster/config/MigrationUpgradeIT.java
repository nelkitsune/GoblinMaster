package ar.utn.tup.goblinmaster.config;

import ar.utn.tup.goblinmaster.support.AbstractIntegrationTest;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * MG-01..03 (Etapa 5 de la reforma): actualizar una base que YA tiene datos.
 *
 * En un schema aparte del mismo contenedor: Flyway hasta V52 (la versión anterior a la reforma),
 * datos como los de esa época, y después hasta la última versión. Se comprueba que no se pierde ni
 * cambia nada de lo que había, y que el esquema resultante es idéntico al de una base limpia.
 */
class MigrationUpgradeIT extends AbstractIntegrationTest {

    private static final String SCHEMA = "gm_upgrade";
    private static final String CLEAN = "goblinmaster_test";
    /** Columnas que V62 borra a propósito (retiro de Cloudinary): no cuentan en la comparación. */
    private static final List<String> RETIRED = List.of("users.avatar_url", "users.avatar_public_id",
            "campaigns.image_url", "campaigns.image_public_id");

    private JdbcTemplate root(String schema) {
        String url = "jdbc:mysql://" + MYSQL.getHost() + ":" + MYSQL.getMappedPort(3306) + "/" + schema
                + "?serverTimezone=UTC&allowPublicKeyRetrieval=true&useSSL=false";
        return new JdbcTemplate(new DriverManagerDataSource(url, "root", MYSQL.getPassword()));
    }

    private Flyway flyway(String target) {
        String url = "jdbc:mysql://" + MYSQL.getHost() + ":" + MYSQL.getMappedPort(3306) + "/" + SCHEMA
                + "?serverTimezone=UTC&allowPublicKeyRetrieval=true&useSSL=false";
        var config = Flyway.configure().dataSource(url, "root", MYSQL.getPassword()).locations("classpath:db/migration");
        if (target != null) config.target(target);
        return config.load();
    }

    /** Datos como los de una instalación anterior a la reforma (V52). */
    private void seedV52(JdbcTemplate db) {
        db.update("INSERT INTO users (id, username, email, password, user_code, role) VALUES "
                + "(1, 'director', 'dm@example.com', 'x', 'U-DM', 'USER'), "
                + "(2, 'jugadora', 'pj@example.com', 'x', 'U-PJ', 'USER'), "
                + "(3, 'admin', 'admin@example.com', 'x', 'U-AD', 'ADMIN')");
        db.update("INSERT INTO campaigns (id, name, owner_id, join_code, active) VALUES "
                + "(1, 'La torre caída', 1, 'GM-OLD001', 1), (2, 'Campaña archivada', 1, 'GM-OLD002', 0)");
        db.update("INSERT INTO campaign_members (campaign_id, user_id, role) VALUES (1, 1, 'OWNER'), (1, 2, 'PLAYER'), (2, 1, 'OWNER')");
        db.update("INSERT INTO characters (id, name, max_hp, base_initiative, is_npc, user_id, created_by_user_id) VALUES "
                + "(1, 'Aldra', 22, 3, 0, 2, 1), (2, 'Tabernero', 8, 0, 1, NULL, 1)");
        db.update("INSERT INTO characters (id, name, max_hp, base_initiative, is_npc, created_by_user_id, deleted_at) VALUES "
                + "(3, 'Retirado', 5, 0, 1, 1, NOW())");
        db.update("INSERT INTO campaign_characters (campaign_id, character_id) VALUES (1, 1), (1, 2), (2, 3)");
        db.update("INSERT INTO session_xp_log (id, campaign_id, xp_gained, description, created_by_user_id) "
                + "VALUES (1, 1, 600, 'Sesión 1', 1)");
        db.update("INSERT INTO session_xp_log_participant (log_id, participant_type, user_id) VALUES (1, 'USER', 2)");
        long school = db.queryForObject("SELECT id FROM spell_schools ORDER BY id LIMIT 1", Long.class);
        db.update("INSERT INTO spells (id, school_id) VALUES (900001, ?)", school);
        db.update("INSERT INTO spell_translations (spell_id, locale, name) VALUES (900001, 'es', 'Chispa casera')");
        db.update("INSERT INTO campaign_spells (campaign_id, spell_id) VALUES (1, 900001)");
        db.update("INSERT INTO feats (id, code) VALUES (900001, 'CASERA_1')");
        db.update("INSERT INTO feat_translations (feat_id, locale, name) VALUES (900001, 'es', 'Dote casera')");
        db.update("INSERT INTO campaign_feats (campaign_id, feat_id) VALUES (1, 900001)");
        db.update("INSERT INTO rules (id) VALUES (900001)");
        db.update("INSERT INTO rule_translations (rule_id, locale, name) VALUES (900001, 'es', 'Regla de la casa')");
        db.update("INSERT INTO campaign_rules (campaign_id, rule_id) VALUES (1, 900001)");
    }

    /** Por tabla: sus columnas en este momento. */
    private Map<String, List<String>> columns(JdbcTemplate db, String schema) {
        Map<String, List<String>> out = new LinkedHashMap<>();
        db.query("SELECT table_name, column_name FROM information_schema.columns WHERE table_schema = ? "
                        + "AND table_name <> 'flyway_schema_history' ORDER BY table_name, ordinal_position",
                rs -> { out.computeIfAbsent(rs.getString(1), k -> new java.util.ArrayList<>()).add(rs.getString(2)); }, schema);
        return out;
    }

    /** El contenido de cada tabla, limitado a las columnas dadas, ordenado: sirve para comparar antes y después. */
    private Map<String, List<String>> snapshot(JdbcTemplate db, Map<String, List<String>> cols) {
        Map<String, List<String>> out = new LinkedHashMap<>();
        cols.forEach((table, cs) -> {
            String expr = "CONCAT_WS('|', " + String.join(", ", cs.stream().map(c -> "IFNULL(CAST(`" + c + "` AS CHAR), '∅')").toList()) + ")";
            out.put(table, db.queryForList("SELECT " + expr + " AS r FROM `" + table + "` ORDER BY r", String.class));
        });
        return out;
    }

    private List<String> structure(JdbcTemplate db, String schema) {
        List<String> out = new java.util.ArrayList<>();
        out.addAll(db.queryForList("SELECT CONCAT_WS(' ', table_name, column_name, column_type, is_nullable, IFNULL(column_default, '∅'), extra) "
                + "FROM information_schema.columns WHERE table_schema = ? ORDER BY 1", String.class, schema));
        out.addAll(db.queryForList("SELECT CONCAT_WS(' ', table_name, index_name, non_unique, seq_in_index, IFNULL(column_name, expression)) "
                + "FROM information_schema.statistics WHERE table_schema = ? ORDER BY 1", String.class, schema));
        out.addAll(db.queryForList("SELECT CONCAT_WS(' ', table_name, constraint_name, referenced_table_name, delete_rule, update_rule) "
                + "FROM information_schema.referential_constraints WHERE constraint_schema = ? ORDER BY 1", String.class, schema));
        out.addAll(db.queryForList("SELECT CONCAT_WS(' ', constraint_name, check_clause) "
                + "FROM information_schema.check_constraints WHERE constraint_schema = ? ORDER BY 1", String.class, schema));
        return out;
    }

    @Test
    void MG01_actualizarDesdeV52ConDatosNoPierdeNiCambiaNadaYElEsquemaQuedaIgualAlDeUnaBaseLimpia() {
        JdbcTemplate admin = root(CLEAN);
        admin.execute("DROP DATABASE IF EXISTS " + SCHEMA);
        admin.execute("CREATE DATABASE " + SCHEMA + " CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci");
        JdbcTemplate db = root(SCHEMA);

        flyway("52").migrate();
        assertThat(db.queryForObject("SELECT MAX(CAST(version AS UNSIGNED)) FROM flyway_schema_history WHERE success = 1", Integer.class))
                .isEqualTo(52);
        seedV52(db);
        Map<String, List<String>> before = columns(db, SCHEMA);
        before.replaceAll((table, cols) -> cols.stream().filter(c -> !RETIRED.contains(table + "." + c)).toList());
        Map<String, List<String>> data = snapshot(db, before);

        var result = flyway(null).migrate();
        assertThat(result.success).isTrue();
        flyway(null).validate();

        // MG-01: lo que había sigue igual, columna por columna (las columnas nuevas no cuentan).
        assertThat(snapshot(db, before)).isEqualTo(data);
        assertThat(db.queryForObject("SELECT COUNT(*) FROM users", Integer.class)).isEqualTo(3);
        assertThat(db.queryForObject("SELECT COUNT(*) FROM campaign_characters", Integer.class)).isEqualTo(3);

        // MG-02: lo nuevo arranca con valores que no cambian el comportamiento anterior.
        assertThat(db.queryForObject("SELECT COUNT(*) FROM campaign_characters WHERE visible_to_players = TRUE", Integer.class)).isEqualTo(3);
        assertThat(db.queryForObject("SELECT COUNT(*) FROM campaign_members WHERE last_opened_at IS NOT NULL", Integer.class)).isZero();
        assertThat(db.queryForObject("SELECT COUNT(*) FROM characters WHERE race IS NOT NULL OR level IS NOT NULL OR image_id IS NOT NULL", Integer.class)).isZero();
        // V58: los monederos de personajes se crean al abrir la tesorería, no en la migración.
        for (String t : List.of("character_attributes", "character_notes", "campaign_encounters", "dice_rolls", "dice_roll_results",
                "wallets", "wallet_movements", "wallet_movement_entries", "treasury_settings", "wallet_movement_reveals")) {
            assertThat(db.queryForObject("SELECT COUNT(*) FROM " + t, Integer.class)).as(t).isZero();
        }

        // MG-03: el esquema actualizado es el mismo que el de una base creada desde cero.
        assertThat(structure(db, SCHEMA)).containsExactlyElementsOf(structure(admin, CLEAN));

        admin.execute("DROP DATABASE " + SCHEMA);
    }

    @Test
    void MG04_conImagenesDeCloudinarySinMigrarV62FallaSinBorrarNada() {
        JdbcTemplate admin = root(CLEAN);
        admin.execute("DROP DATABASE IF EXISTS " + SCHEMA);
        admin.execute("CREATE DATABASE " + SCHEMA + " CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci");
        JdbcTemplate db = root(SCHEMA);

        flyway("52").migrate();
        seedV52(db);
        db.update("UPDATE campaigns SET image_url = 'https://res.cloudinary.com/demo/image/upload/v1/portada.jpg' WHERE id = 1");

        assertThatThrownBy(() -> flyway(null).migrate()).hasStackTraceContaining("chk_v62_todo_migrado");
        assertThat(db.queryForObject("SELECT image_url FROM campaigns WHERE id = 1", String.class)).contains("res.cloudinary.com");
        assertThat(db.queryForObject("SELECT COUNT(*) FROM image_migrations", Integer.class)).isZero();

        admin.execute("DROP DATABASE " + SCHEMA);
    }
}
