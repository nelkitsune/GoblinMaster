package ar.utn.tup.goblinmaster.common.web;

import ar.utn.tup.goblinmaster.common.i18n.Messages;
import ar.utn.tup.goblinmaster.common.exception.BadRequestException;
import ar.utn.tup.goblinmaster.common.exception.ConflictException;
import ar.utn.tup.goblinmaster.common.exception.ForbiddenException;
import ar.utn.tup.goblinmaster.common.exception.NotFoundException;
import ar.utn.tup.goblinmaster.users.UserNotFoundException;
import ar.utn.tup.goblinmaster.users.UsernameAlreadyExistsException;
import jakarta.persistence.EntityNotFoundException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.ConstraintViolationException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.support.MissingServletRequestPartException;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.NoSuchElementException;

/**
 * Traduce las excepciones a respuestas HTTP con el formato {@link ApiError}.
 * Los errores 500 nunca exponen detalles internos: se registran en el log.
 */
@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ApiError> handleValidation(MethodArgumentNotValidException ex, HttpServletRequest req) {
        Map<String, String> fields = new LinkedHashMap<>();
        ex.getBindingResult().getFieldErrors()
                .forEach(err -> fields.putIfAbsent(err.getField(), err.getDefaultMessage()));
        String message = fields.isEmpty() ? Messages.t("error.invalidData") : fields.values().iterator().next();
        ApiError body = new ApiError(Instant.now(), 400, "BAD_REQUEST", message, req.getRequestURI(), fields);
        return ResponseEntity.badRequest().body(body);
    }

    @ExceptionHandler(ConstraintViolationException.class)
    public ResponseEntity<ApiError> handleConstraint(ConstraintViolationException ex, HttpServletRequest req) {
        String message = ex.getConstraintViolations().stream()
                .findFirst().map(v -> v.getMessage()).orElse(Messages.t("error.invalidData"));
        return build(HttpStatus.BAD_REQUEST, message, req);
    }

    /** Errores de negocio: el mensaje ya está traducido y es para el usuario. */
    @ExceptionHandler(BadRequestException.class)
    public ResponseEntity<ApiError> handleBusinessBadRequest(BadRequestException ex, HttpServletRequest req) {
        return build(HttpStatus.BAD_REQUEST, ex.getMessage(), req);
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<ApiError> handleTypeMismatch(MethodArgumentTypeMismatchException ex, HttpServletRequest req) {
        return build(HttpStatus.BAD_REQUEST, Messages.t("error.param.invalid", ex.getName()), req);
    }

    /**
     * Parámetros faltantes y IllegalArgumentException de librerías: 400 con un mensaje genérico.
     * El texto original (en inglés y con detalles internos) solo va al log.
     */
    @ExceptionHandler({
            IllegalArgumentException.class,
            MissingServletRequestParameterException.class,
            MissingServletRequestPartException.class
    })
    public ResponseEntity<ApiError> handleBadRequest(Exception ex, HttpServletRequest req) {
        log.warn("Petición inválida en {} {}: {}", req.getMethod(), req.getRequestURI(), ex.getMessage());
        return build(HttpStatus.BAD_REQUEST, Messages.t("error.invalidData"), req);
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ApiError> handleUnreadable(HttpMessageNotReadableException ex, HttpServletRequest req) {
        return build(HttpStatus.BAD_REQUEST, Messages.t("error.invalidBody"), req);
    }

    @ExceptionHandler(DisabledException.class)
    public ResponseEntity<ApiError> handleDisabled(DisabledException ex, HttpServletRequest req) {
        return build(HttpStatus.UNAUTHORIZED, Messages.t("error.auth.badCredentials"), req);
    }

    @ExceptionHandler(AuthenticationException.class)
    public ResponseEntity<ApiError> handleAuthentication(AuthenticationException ex, HttpServletRequest req) {
        return build(HttpStatus.UNAUTHORIZED, Messages.t("error.auth.badCredentials"), req);
    }

    @ExceptionHandler({ForbiddenException.class, SecurityException.class, AccessDeniedException.class})
    public ResponseEntity<ApiError> handleForbidden(RuntimeException ex, HttpServletRequest req) {
        // Sin sesión, la respuesta correcta es 401 ("iniciá sesión"), no 403.
        var current = org.springframework.security.core.context.SecurityContextHolder.getContext().getAuthentication();
        if (current == null || !current.isAuthenticated()
                || current instanceof org.springframework.security.authentication.AnonymousAuthenticationToken) {
            return build(HttpStatus.UNAUTHORIZED, Messages.t("error.auth.required"), req);
        }
        String message = ex.getMessage() != null && !ex.getMessage().isBlank()
                ? ex.getMessage()
                : Messages.t("error.forbidden");
        if (ex instanceof AccessDeniedException && "Access Denied".equals(message)) {
            message = Messages.t("error.forbidden");
        }
        return build(HttpStatus.FORBIDDEN, message, req);
    }

    @ExceptionHandler({NotFoundException.class, UserNotFoundException.class, EntityNotFoundException.class})
    public ResponseEntity<ApiError> handleNotFound(RuntimeException ex, HttpServletRequest req) {
        return build(HttpStatus.NOT_FOUND, ex.getMessage() != null ? ex.getMessage() : Messages.t("error.notFound"), req);
    }

    @ExceptionHandler(NoSuchElementException.class)
    public ResponseEntity<ApiError> handleNoSuchElement(NoSuchElementException ex, HttpServletRequest req) {
        // orElseThrow() sin mensaje produce "No value present": lo reemplazamos.
        String message = ex.getMessage() == null || ex.getMessage().equals("No value present")
                ? Messages.t("error.notFound")
                : ex.getMessage();
        return build(HttpStatus.NOT_FOUND, message, req);
    }

    @ExceptionHandler(NoResourceFoundException.class)
    public ResponseEntity<ApiError> handleNoResource(NoResourceFoundException ex, HttpServletRequest req) {
        return build(HttpStatus.NOT_FOUND, Messages.t("error.noRoute"), req);
    }

    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    public ResponseEntity<ApiError> handleMethod(HttpRequestMethodNotSupportedException ex, HttpServletRequest req) {
        return build(HttpStatus.METHOD_NOT_ALLOWED, Messages.t("error.methodNotAllowed"), req);
    }

    @ExceptionHandler({ConflictException.class, UsernameAlreadyExistsException.class})
    public ResponseEntity<ApiError> handleConflict(RuntimeException ex, HttpServletRequest req) {
        return build(HttpStatus.CONFLICT, ex.getMessage(), req);
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<ApiError> handleIntegrity(DataIntegrityViolationException ex, HttpServletRequest req) {
        log.warn("Violación de integridad en {}: {}", req.getRequestURI(), ex.getMostSpecificCause().getMessage());
        return build(HttpStatus.CONFLICT, Messages.t("error.conflict"), req);
    }

    @ExceptionHandler(ar.utn.tup.goblinmaster.common.exception.TooManyRequestsException.class)
    public ResponseEntity<ApiError> handleTooMany(ar.utn.tup.goblinmaster.common.exception.TooManyRequestsException ex,
                                                  HttpServletRequest req) {
        return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS)
                .header(org.springframework.http.HttpHeaders.RETRY_AFTER, String.valueOf(ex.getRetryAfterSeconds()))
                .body(ApiError.of(429, HttpStatus.TOO_MANY_REQUESTS.name(), ex.getMessage(), req.getRequestURI()));
    }

    /** Un servicio del que depende la operación (por ejemplo, el de imágenes) no respondió. */
    @ExceptionHandler(ar.utn.tup.goblinmaster.common.exception.ServiceUnavailableException.class)
    public ResponseEntity<ApiError> handleUnavailable(ar.utn.tup.goblinmaster.common.exception.ServiceUnavailableException ex,
                                                      HttpServletRequest req) {
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                .header(org.springframework.http.HttpHeaders.RETRY_AFTER, "30")
                .body(ApiError.of(503, HttpStatus.SERVICE_UNAVAILABLE.name(), ex.getMessage(), req.getRequestURI()));
    }

    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public ResponseEntity<ApiError> handleUploadSize(MaxUploadSizeExceededException ex, HttpServletRequest req) {
        return build(HttpStatus.PAYLOAD_TOO_LARGE, Messages.t("error.image.tooLarge"), req);
    }

    /** Content-Type que el endpoint no acepta (por ejemplo, texto donde se espera JSON). */
    @ExceptionHandler(org.springframework.web.HttpMediaTypeNotSupportedException.class)
    public ResponseEntity<ApiError> handleMediaType(org.springframework.web.HttpMediaTypeNotSupportedException ex,
                                                    HttpServletRequest req) {
        return build(HttpStatus.UNSUPPORTED_MEDIA_TYPE, Messages.t("error.mediaType"), req);
    }

    /** El cliente pide un formato que no se produce: se responde 406 sin cuerpo (no hay formato aceptable). */
    @ExceptionHandler(org.springframework.web.HttpMediaTypeNotAcceptableException.class)
    public ResponseEntity<Void> handleNotAcceptable(org.springframework.web.HttpMediaTypeNotAcceptableException ex) {
        return ResponseEntity.status(HttpStatus.NOT_ACCEPTABLE).build();
    }

    /** Subida que no es multipart o está mal formada. */
    @ExceptionHandler(org.springframework.web.multipart.MultipartException.class)
    public ResponseEntity<ApiError> handleMultipart(org.springframework.web.multipart.MultipartException ex, HttpServletRequest req) {
        log.warn("Subida inválida en {} {}: {}", req.getMethod(), req.getRequestURI(), ex.getMessage());
        return build(HttpStatus.BAD_REQUEST, Messages.t("error.invalidUpload"), req);
    }

    /** Orden por una propiedad que no existe (?sort=foo). */
    @ExceptionHandler(org.springframework.data.mapping.PropertyReferenceException.class)
    public ResponseEntity<ApiError> handleSort(org.springframework.data.mapping.PropertyReferenceException ex, HttpServletRequest req) {
        return build(HttpStatus.BAD_REQUEST, Messages.t("error.param.invalid", "sort"), req);
    }

    /**
     * Bloqueo que no se pudo tomar (espera agotada o deadlock elegido como víctima): otra
     * operación tocó los mismos datos a la vez. Nada quedó a medias (la transacción se revirtió),
     * así que es un conflicto que se resuelve reintentando, no un error del servidor.
     */
    @ExceptionHandler(org.springframework.dao.ConcurrencyFailureException.class)
    public ResponseEntity<ApiError> handleConcurrency(org.springframework.dao.ConcurrencyFailureException ex, HttpServletRequest req) {
        log.warn("Conflicto de concurrencia en {} {}: {}", req.getMethod(), req.getRequestURI(), ex.getMostSpecificCause().getMessage());
        return build(HttpStatus.CONFLICT, Messages.t("error.concurrency"), req);
    }

    /**
     * Un CHECK de la base rechazó el dato (MySQL 3819). Spring no lo clasifica como violación de
     * integridad, así que sin esto salía como 500. Cualquier otro error de acceso a datos sigue
     * siendo un 500.
     */
    @ExceptionHandler(org.springframework.dao.DataAccessException.class)
    public ResponseEntity<ApiError> handleDataAccess(org.springframework.dao.DataAccessException ex, HttpServletRequest req) {
        for (Throwable t = ex; t != null; t = t.getCause()) {
            if (t instanceof java.sql.SQLException sql && sql.getErrorCode() == 3819) {
                log.warn("CHECK violado en {} {}: {}", req.getMethod(), req.getRequestURI(), sql.getMessage());
                return build(HttpStatus.BAD_REQUEST, Messages.t("error.invalidData"), req);
            }
        }
        return handleUnexpected(ex, req);
    }

    @ExceptionHandler(ResponseStatusException.class)
    public ResponseEntity<ApiError> handleResponseStatus(ResponseStatusException ex, HttpServletRequest req) {
        HttpStatusCode status = ex.getStatusCode();
        String message = ex.getReason() != null ? ex.getReason() : HttpStatus.valueOf(status.value()).getReasonPhrase();
        return build(HttpStatus.valueOf(status.value()), message, req);
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiError> handleUnexpected(Exception ex, HttpServletRequest req) {
        log.error("Error no controlado en {} {}", req.getMethod(), req.getRequestURI(), ex);
        return build(HttpStatus.INTERNAL_SERVER_ERROR, Messages.t("error.unexpected"), req);
    }

    private ResponseEntity<ApiError> build(HttpStatus status, String message, HttpServletRequest req) {
        return ResponseEntity.status(status)
                .body(ApiError.of(status.value(), status.name(), message, req.getRequestURI()));
    }
}
