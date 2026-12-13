package ar.utn.tup.goblinmaster.support;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.containers.MySQLContainer;

/**
 * Base de los tests de integración (*IT): levanta la aplicación completa contra un MySQL 8.0
 * vacío en Docker. Flyway aplica todas las migraciones al arrancar e Hibernate valida el esquema.
 *
 * El contenedor es único para toda la corrida (patrón singleton) y se comparte entre clases.
 * Cada test crea sus propios datos con nombres únicos, así que no hace falta limpiar la base.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@org.springframework.context.annotation.Import(ImageTestConfig.class)
public abstract class AbstractIntegrationTest {

    @ServiceConnection
    protected static final MySQLContainer<?> MYSQL = new MySQLContainer<>("mysql:8.0")
            .withDatabaseName("goblinmaster_test")
            .withCommand("--character-set-server=utf8mb4", "--collation-server=utf8mb4_0900_ai_ci");

    static {
        MYSQL.start();
    }

    @Autowired
    protected MockMvc mvc;
    @Autowired
    protected ObjectMapper json;
    @Autowired
    protected JdbcTemplate jdbc;

    protected TestApi api;

    @BeforeEach
    void setUpApi() {
        api = new TestApi(mvc, json, jdbc);
    }
}
