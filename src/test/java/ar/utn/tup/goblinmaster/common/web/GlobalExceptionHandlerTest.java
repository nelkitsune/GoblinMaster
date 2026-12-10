package ar.utn.tup.goblinmaster.common.web;

import org.junit.jupiter.api.Test;
import org.springframework.jdbc.UncategorizedSQLException;
import org.springframework.mock.web.MockHttpServletRequest;

import java.sql.SQLException;

import static org.assertj.core.api.Assertions.assertThat;

/** ER-09: un CHECK de MySQL violado (3819) es un 400, no un 500; otro error de datos sigue siendo 500. */
class GlobalExceptionHandlerTest {

    private final GlobalExceptionHandler handler = new GlobalExceptionHandler();

    @Test
    void ER09_checkVioladoDa400YElRestoDeErroresDeDatos500() {
        MockHttpServletRequest req = new MockHttpServletRequest("POST", "/api/x");
        var check = new UncategorizedSQLException("insert", "INSERT ...",
                new SQLException("Check constraint 'chk' is violated.", "HY000", 3819));
        assertThat(handler.handleDataAccess(check, req).getStatusCode().value()).isEqualTo(400);

        var other = new UncategorizedSQLException("select", "SELECT ...", new SQLException("boom", "HY000", 1234));
        assertThat(handler.handleDataAccess(other, req).getStatusCode().value()).isEqualTo(500);
    }
}
