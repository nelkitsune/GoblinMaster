package ar.utn.tup.goblinmaster.common.images;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.images.builder.ImageFromDockerfile;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Duration;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * GK-01..05: contrato entre Spring y el servicio de imágenes real. Construye la imagen Docker de
 * image-service/ (respeta su .dockerignore; la primera vez tarda) y prueba contra ella el cliente
 * HTTP y la firma de URL de Spring, tal como se configuran en la aplicación.
 */
class ImageServiceContractIT {

    private static final String TOKEN = "contrato-token-0123456789-abcdefghijklmnop";
    private static final String KEYS = "c1:contrato-firma-0123456789-abcdefghijklmnop";

    private static GenericContainer<?> service;
    private static ImageServiceClient client;
    private static ImageUrls urls;
    private static String base;
    private static final HttpClient http = HttpClient.newHttpClient();

    @BeforeAll
    static void start() {
        service = new GenericContainer<>(new ImageFromDockerfile("goblinmaster-images-contract", false)
                .withDockerfile(Path.of("image-service", "Dockerfile")))
                .withEnv("IMAGE_SERVICE_TOKEN", TOKEN)
                .withEnv("IMAGE_URL_SIGNING_KEYS", KEYS)
                .withExposedPorts(3100)
                .waitingFor(Wait.forHttp("/health").forStatusCode(200))
                .withStartupTimeout(Duration.ofMinutes(2));
        service.start();
        base = "http://" + service.getHost() + ":" + service.getMappedPort(3100);
        var props = new ImagesProperties(base, TOKEN, KEYS, "/media", Duration.ofSeconds(2), Duration.ofSeconds(30),
                2, false, false, Duration.ofHours(1));
        client = new ImagesConfig().imageServiceClient(props);
        urls = new ImageUrls(new ImageUrlSigner(props), props);
    }

    @AfterAll
    static void stop() {
        if (service != null) service.stop();
    }

    private static byte[] png(int w, int h) throws Exception {
        var img = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
        var g = img.createGraphics();
        g.setColor(new Color(120, 40, 200));
        g.fillRect(0, 0, w, h);
        g.setColor(Color.ORANGE);
        g.fillOval(w / 4, h / 4, w / 2, h / 2);
        g.dispose();
        var out = new ByteArrayOutputStream();
        ImageIO.write(img, "png", out);
        return out.toByteArray();
    }

    private static HttpResponse<byte[]> fetch(String path) throws Exception {
        return http.send(HttpRequest.newBuilder(URI.create(base + path)).GET().build(), HttpResponse.BodyHandlers.ofByteArray());
    }

    private static Image activeImage(ImageCategory category, String uuid) throws Exception {
        Image image = Image.pending(category, 1L, ImageSource.UPLOAD);
        var f = Image.class.getDeclaredField("uuid");
        f.setAccessible(true);
        f.set(image, uuid);
        image.stored(new ImageServiceClient.StoredImage(uuid, 1, 1, 1, 1));
        image.activate();
        return image;
    }

    @Test
    void gk01_subeUnPngYRepetirLaSubidaEsIdempotente() throws Exception {
        String id = UUID.randomUUID().toString();
        byte[] data = png(2400, 1600);
        var stored = client.put(ImageCategory.CAMPAIGN, id, data);
        // El servicio informa las dimensiones de lo que guarda (la variante large, lado mayor
        // 1920 sin deformar), no las del original.
        assertThat(stored.width()).isEqualTo(1920);
        assertThat(stored.height()).isEqualTo(1280);
        assertThat(stored.originalBytes()).isEqualTo(data.length);
        assertThat(client.put(ImageCategory.CAMPAIGN, id, data)).isEqualTo(stored);
        assertThat(client.get(ImageCategory.CAMPAIGN, id)).contains(stored);

        // Pública: se sirve sin firma, en WebP y reducida a la caja de la variante.
        var res = fetch(urls.url(activeImage(ImageCategory.CAMPAIGN, id)));
        assertThat(res.statusCode()).isEqualTo(200);
        assertThat(res.headers().firstValue("content-type")).contains("image/webp");
    }

    @Test
    void gk02_rechazaSvgYArchivosQueNoSonImagenes() {
        byte[] svg = "<svg xmlns=\"http://www.w3.org/2000/svg\"><script>alert(1)</script></svg>".getBytes(StandardCharsets.UTF_8);
        assertThatThrownBy(() -> client.put(ImageCategory.AVATAR, UUID.randomUUID().toString(), svg))
                .isInstanceOf(ImageRejectedException.class).extracting("code").isEqualTo("unsupported_format");
        assertThatThrownBy(() -> client.put(ImageCategory.AVATAR, UUID.randomUUID().toString(), png(10, 10)))
                .isInstanceOf(ImageRejectedException.class).extracting("code").isEqualTo("invalid_dimensions");
    }

    @Test
    void gk03_laUrlFirmadaDeSpringLaAceptaElServicioYSinFirmaNo() throws Exception {
        String id = UUID.randomUUID().toString();
        client.put(ImageCategory.CHARACTER, id, png(800, 600));
        String signed = urls.url(activeImage(ImageCategory.CHARACTER, id));
        assertThat(fetch(signed).statusCode()).isEqualTo(200);
        assertThat(fetch(signed.replace("/standard?", "/thumb?")).statusCode()).isEqualTo(200);

        String unsigned = signed.substring(0, signed.indexOf('?'));
        assertThat(fetch(unsigned).statusCode()).isEqualTo(404);
        String tampered = signed.substring(0, signed.length() - 2) + (signed.endsWith("AA") ? "BB" : "AA");
        assertThat(fetch(tampered).statusCode()).isEqualTo(404);
        // La firma de un personaje no sirve para otro.
        String other = UUID.randomUUID().toString();
        client.put(ImageCategory.CHARACTER, other, png(800, 600));
        assertThat(fetch(signed.replace(id, other)).statusCode()).isEqualTo(404);
    }

    @Test
    void gk04_borrarYListar() throws Exception {
        String id = UUID.randomUUID().toString();
        client.put(ImageCategory.AVATAR, id, png(300, 300));
        assertThat(client.listOlderThan(ImageCategory.AVATAR, java.time.Instant.now().plusSeconds(60), 500)).contains(id);
        assertThat(client.delete(ImageCategory.AVATAR, id)).isTrue();
        assertThat(client.delete(ImageCategory.AVATAR, id)).isFalse();
        assertThat(client.get(ImageCategory.AVATAR, id)).isEmpty();
        assertThat(fetch("/media/users/" + id + "/standard").statusCode()).isEqualTo(404);
    }

    @Test
    void gk05_conOtroTokenElServicioNoAtiende() {
        var props = new ImagesProperties(base, "otro-token-0123456789-abcdefghijklmnopq", KEYS, "/media",
                Duration.ofSeconds(2), Duration.ofSeconds(30), 1, false, false, Duration.ofHours(1));
        var intruder = new ImagesConfig().imageServiceClient(props);
        assertThatThrownBy(() -> intruder.get(ImageCategory.AVATAR, UUID.randomUUID().toString()))
                .isInstanceOf(IllegalStateException.class);
    }
}
