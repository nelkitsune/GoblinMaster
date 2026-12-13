package ar.utn.tup.goblinmaster.common.images;

import com.fasterxml.jackson.databind.JsonNode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Supplier;

/**
 * Cliente HTTP del servicio de imágenes.
 *
 * <p>Reintentos: solo ante errores de red, 429 y 5xx, y solo porque todas las operaciones son
 * idempotentes (la subida va con un UUID que fija Spring: repetirla no duplica la imagen). Un
 * 4xx no se reintenta: el resultado sería el mismo.
 *
 * <p>Las respuestas se validan: una subida tiene que devolver el mismo id, formato WebP, las
 * tres variantes y dimensiones y tamaños positivos. Si no, se trata como una falla del servicio.
 */
public class HttpImageServiceClient implements ImageServiceClient {

    private static final Logger log = LoggerFactory.getLogger(HttpImageServiceClient.class);
    private static final List<String> VARIANTS = List.of("thumb", "standard", "large");

    private final RestClient rest;
    private final int maxAttempts;
    private final Duration backoff;

    public HttpImageServiceClient(RestClient rest, int maxAttempts, Duration backoff) {
        this.rest = rest;
        this.maxAttempts = Math.max(1, maxAttempts);
        this.backoff = backoff;
    }

    @Override
    public StoredImage put(ImageCategory category, String uuid, byte[] data) {
        return withRetry("subir", () -> rest.put()
                .uri("/internal/images/{category}/{id}?visibility={visibility}",
                        category.folder(), uuid, category.visibility().apiValue())
                .contentType(MediaType.APPLICATION_OCTET_STREAM)
                .body(data)
                .exchange((req, res) -> {
                    int status = res.getStatusCode().value();
                    if (status == 200 || status == 201) return parseStored(res.bodyTo(JsonNode.class), uuid);
                    throw toError(status, readBody(res));
                }));
    }

    @Override
    public Optional<StoredImage> get(ImageCategory category, String uuid) {
        return withRetry("consultar", () -> rest.get()
                .uri("/internal/images/{category}/{id}", category.folder(), uuid)
                .exchange((req, res) -> {
                    int status = res.getStatusCode().value();
                    if (status == 200) return Optional.of(parseStored(res.bodyTo(JsonNode.class), uuid));
                    if (status == 404) return Optional.<StoredImage>empty();
                    throw toError(status, readBody(res));
                }));
    }

    @Override
    public boolean delete(ImageCategory category, String uuid) {
        return withRetry("borrar", () -> rest.delete()
                .uri("/internal/images/{category}/{id}", category.folder(), uuid)
                .exchange((req, res) -> {
                    int status = res.getStatusCode().value();
                    if (status == 204) return true;
                    if (status == 404) return false;
                    throw toError(status, readBody(res));
                }));
    }

    @Override
    public List<String> listOlderThan(ImageCategory category, Instant olderThan, int limit) {
        return withRetry("listar", () -> rest.get()
                .uri("/internal/images/{category}?olderThan={olderThan}&limit={limit}",
                        category.folder(), olderThan.toString(), limit)
                .exchange((req, res) -> {
                    int status = res.getStatusCode().value();
                    if (status != 200) throw toError(status, readBody(res));
                    JsonNode body = res.bodyTo(JsonNode.class);
                    List<String> ids = new ArrayList<>();
                    if (body != null) body.path("items").forEach(item -> ids.add(item.path("id").asText()));
                    return ids;
                }));
    }

    // ------------------------------------------------------------------ helpers

    /** Error que vale la pena reintentar (red, 429, 5xx). */
    private static final class RetryableException extends RuntimeException {
        RetryableException(String message) {
            super(message);
        }
    }

    private <T> T withRetry(String operation, Supplier<T> call) {
        RuntimeException last = null;
        for (int attempt = 1; attempt <= maxAttempts; attempt++) {
            try {
                return call.get();
            } catch (ResourceAccessException | RetryableException e) {
                last = e;
                log.warn("Servicio de imágenes: falló {} (intento {} de {}): {}", operation, attempt, maxAttempts, e.getMessage());
                if (attempt < maxAttempts) sleep(backoff.multipliedBy(attempt));
            } catch (RestClientResponseException e) {
                // No debería llegar: los estados se resuelven en exchange.
                throw new ImageServiceUnavailableException("Respuesta inesperada del servicio de imágenes", e);
            }
        }
        throw new ImageServiceUnavailableException("El servicio de imágenes no respondió al " + operation, last);
    }

    private static RuntimeException toError(int status, JsonNode body) {
        String code = body == null ? "" : body.path("error").path("code").asText("");
        return switch (status) {
            case 400, 413, 415, 422 -> new ImageRejectedException(code.isBlank() ? "unsupported_format" : code);
            case 401 -> new IllegalStateException("El servicio de imágenes rechazó el token: revisá IMAGE_SERVICE_TOKEN");
            case 409 -> new IllegalStateException("El servicio de imágenes ya tiene ese id con otro archivo");
            case 429 -> new RetryableException("Límite de pedidos del servicio de imágenes");
            // Procesar la imagen tardó demasiado: reintentar la haría esperar otra vez lo mismo.
            case 503 -> "timeout".equals(code)
                    ? new ImageServiceUnavailableException("El servicio de imágenes tardó demasiado en procesar el archivo", null)
                    : new RetryableException("El servicio de imágenes está ocupado");
            default -> status >= 500
                    ? new RetryableException("El servicio de imágenes respondió " + status)
                    : new ImageServiceUnavailableException("Respuesta inesperada del servicio de imágenes: " + status, null);
        };
    }

    private static JsonNode readBody(RestClient.RequestHeadersSpec.ConvertibleClientHttpResponse res) {
        try {
            return res.bodyTo(JsonNode.class);
        } catch (RuntimeException e) {
            return null;
        }
    }

    private static StoredImage parseStored(JsonNode body, String expectedId) {
        if (body == null) throw invalid("sin cuerpo");
        if (!expectedId.equals(body.path("id").asText())) throw invalid("id distinto");
        if (!"webp".equals(body.path("format").asText())) throw invalid("formato distinto de webp");
        for (String v : VARIANTS) {
            if (!body.path("variants").path(v).path("path").isTextual()) throw invalid("falta la variante " + v);
        }
        int width = body.path("width").asInt(0);
        int height = body.path("height").asInt(0);
        long original = body.path("originalBytes").asLong(0);
        long stored = body.path("storedBytes").asLong(0);
        if (width <= 0 || height <= 0 || original <= 0 || stored <= 0) throw invalid("dimensiones o tamaños inválidos");
        return new StoredImage(expectedId, width, height, original, stored);
    }

    private static ImageServiceUnavailableException invalid(String detail) {
        return new ImageServiceUnavailableException("Respuesta inválida del servicio de imágenes: " + detail, null);
    }

    private static void sleep(Duration d) {
        if (d.isZero() || d.isNegative()) return;
        try {
            Thread.sleep(d.toMillis());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

}
