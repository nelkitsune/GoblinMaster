package ar.utn.tup.goblinmaster.common.images;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;

/**
 * Configuración del servicio de imágenes ({@code app.images.*}). Se valida al arrancar: con un
 * secreto corto o una clave mal escrita la aplicación no levanta.
 *
 * @param serviceUrl      URL interna del servicio (sin barra final)
 * @param serviceToken    token que se manda en {@code Authorization: Bearer}
 * @param signingKeys     claves de firma de URL, {@code kid:secreto[,kid:secreto]}; firma la primera
 * @param publicPath      prefijo con el que el navegador pide las imágenes
 * @param connectTimeout  tiempo máximo para conectar
 * @param readTimeout     tiempo máximo de respuesta (procesar una imagen grande lleva unos segundos)
 * @param maxAttempts     intentos ante errores de red o 5xx (solo operaciones idempotentes)
 * @param cleanupEnabled  si corre el barrido programado (reintentar borrados y limpiar subidas a
 *                        medias: solo toca filas de esta base)
 * @param orphanSweepEnabled si el barrido también borra del servicio los archivos que esta base no
 *                        conoce. Solo con un servicio de imágenes exclusivo de esta base: si dos
 *                        backends (por ejemplo, desarrollo y E2E) comparten el servicio, cada uno
 *                        borraría las imágenes del otro
 * @param pendingGrace    antigüedad a partir de la cual una subida a medias o un archivo sin
 *                        referencia se consideran abandonados
 */
@ConfigurationProperties("app.images")
public record ImagesProperties(
        String serviceUrl,
        String serviceToken,
        String signingKeys,
        String publicPath,
        Duration connectTimeout,
        Duration readTimeout,
        int maxAttempts,
        boolean cleanupEnabled,
        boolean orphanSweepEnabled,
        Duration pendingGrace) {

    private static final int MIN_SECRET = 32;

    public record SigningKey(String id, byte[] secret) {}

    public ImagesProperties {
        if (serviceUrl == null || !serviceUrl.matches("https?://[^\\s]+")) {
            throw new IllegalArgumentException("app.images.service-url tiene que ser una URL http(s)");
        }
        serviceUrl = serviceUrl.replaceAll("/+$", "");
        if (serviceToken == null || serviceToken.length() < MIN_SECRET) {
            throw new IllegalArgumentException("IMAGE_SERVICE_TOKEN tiene que tener al menos " + MIN_SECRET + " caracteres");
        }
        if (publicPath == null || !publicPath.startsWith("/")) publicPath = "/media";
        publicPath = publicPath.replaceAll("/+$", "");
        if (connectTimeout == null) connectTimeout = Duration.ofSeconds(2);
        if (readTimeout == null) readTimeout = Duration.ofSeconds(30);
        if (maxAttempts < 1) maxAttempts = 3;
        if (pendingGrace == null) pendingGrace = Duration.ofHours(1);
        parseKeys(signingKeys);
    }

    /** Claves de firma; la primera es la actual. */
    public List<SigningKey> keys() {
        return parseKeys(signingKeys);
    }

    private static List<SigningKey> parseKeys(String raw) {
        if (raw == null || raw.isBlank()) throw new IllegalArgumentException("Falta IMAGE_URL_SIGNING_KEYS");
        List<SigningKey> keys = new ArrayList<>();
        var ids = new HashSet<String>();
        for (String part : raw.split(",")) {
            int sep = part.indexOf(':');
            String id = sep > 0 ? part.substring(0, sep).trim() : "";
            String secret = sep > 0 ? part.substring(sep + 1).trim() : "";
            if (!id.matches("[A-Za-z0-9_-]{1,16}")) {
                throw new IllegalArgumentException("IMAGE_URL_SIGNING_KEYS: cada clave va como kid:secreto");
            }
            if (secret.length() < MIN_SECRET) {
                throw new IllegalArgumentException("IMAGE_URL_SIGNING_KEYS: cada secreto tiene que tener al menos " + MIN_SECRET + " caracteres");
            }
            if (!ids.add(id)) throw new IllegalArgumentException("IMAGE_URL_SIGNING_KEYS: kid repetido");
            keys.add(new SigningKey(id, secret.getBytes(StandardCharsets.UTF_8)));
        }
        return List.copyOf(keys);
    }

    @Override
    public String toString() {
        // Sin secretos en los logs ni en /actuator.
        return "ImagesProperties[serviceUrl=" + serviceUrl + ", publicPath=" + publicPath + "]";
    }
}
