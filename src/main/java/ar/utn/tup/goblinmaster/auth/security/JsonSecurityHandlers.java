package ar.utn.tup.goblinmaster.auth.security;

import ar.utn.tup.goblinmaster.common.i18n.Messages;
import ar.utn.tup.goblinmaster.common.web.ApiError;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

/**
 * Respuestas JSON (formato {@link ApiError}) para los rechazos que ocurren en la
 * cadena de filtros de seguridad, antes de llegar a los controladores.
 */
@Component
public class JsonSecurityHandlers {

    private final ObjectMapper objectMapper;

    public JsonSecurityHandlers(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    /** Sin credenciales o con un token inválido: 401. */
    public AuthenticationEntryPoint authenticationEntryPoint() {
        return (request, response, ex) ->
                write(response, request, HttpStatus.UNAUTHORIZED, Messages.t("error.auth.required"));
    }

    /** Autenticado pero sin el rol requerido: 403. */
    public AccessDeniedHandler accessDeniedHandler() {
        return (request, response, ex) ->
                write(response, request, HttpStatus.FORBIDDEN, Messages.t("error.forbidden"));
    }

    private void write(HttpServletResponse response, HttpServletRequest request, HttpStatus status, String message)
            throws IOException {
        response.setStatus(status.value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        objectMapper.writeValue(response.getOutputStream(),
                ApiError.of(status.value(), status.name(), message, request.getRequestURI()));
    }
}
