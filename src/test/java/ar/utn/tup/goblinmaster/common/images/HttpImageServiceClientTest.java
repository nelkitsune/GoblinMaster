package ar.utn.tup.goblinmaster.common.images;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.test.web.client.ExpectedCount;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.http.HttpClient;
import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.Executors;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.*;
import static org.springframework.test.web.client.response.MockRestResponseCreators.*;

/** GU-13..21: cliente HTTP del servicio de imágenes (respuestas, errores, reintentos, timeouts). */
class HttpImageServiceClientTest {

    private static final String ID = "0f8fad5b-d9cb-469f-a165-70867728950e";
    private static final String URL = "http://images/internal/images/characters/" + ID;

    private MockRestServiceServer server;
    private HttpImageServiceClient client;

    @BeforeEach
    void setUp() {
        RestClient.Builder builder = RestClient.builder().baseUrl("http://images");
        server = MockRestServiceServer.bindTo(builder).build();
        client = new HttpImageServiceClient(builder.build(), 3, Duration.ZERO);
    }

    static String body(String id, String format, boolean allVariants) {
        String variants = "\"thumb\":{\"path\":\"/m/t\"},\"standard\":{\"path\":\"/m/s\"}"
                + (allVariants ? ",\"large\":{\"path\":\"/m/l\"}" : "");
        return """
            {"id":"%s","format":"%s","width":640,"height":480,"originalBytes":1000,"storedBytes":400,
             "variants":{%s}}""".formatted(id, format, variants);
    }

    private static String error(String code) {
        return "{\"error\":{\"code\":\"" + code + "\",\"message\":\"x\"}}";
    }

    @Test
    void gu13_subidaValidaConVisibilidadDeLaCategoria() {
        server.expect(requestTo(URL + "?visibility=signed"))
                .andExpect(method(HttpMethod.PUT))
                .andExpect(content().contentType(MediaType.APPLICATION_OCTET_STREAM))
                .andRespond(withStatus(HttpStatus.CREATED).contentType(MediaType.APPLICATION_JSON).body(body(ID, "webp", true)));
        var stored = client.put(ImageCategory.CHARACTER, ID, new byte[]{1, 2, 3});
        assertThat(stored).isEqualTo(new ImageServiceClient.StoredImage(ID, 640, 480, 1000, 400));
        server.verify();
    }

    @Test
    void gu14_rechazosDelServicioSeTraducenYNoSeReintentan() {
        for (var c : new Object[][]{{415, "unsupported_format"}, {413, "file_too_large"}, {422, "invalid_dimensions"}, {400, "file_empty"}}) {
            server.reset();
            server.expect(ExpectedCount.once(), requestTo(URL + "?visibility=signed"))
                    .andRespond(withStatus(HttpStatus.valueOf((int) c[0])).contentType(MediaType.APPLICATION_JSON).body(error((String) c[1])));
            assertThatThrownBy(() -> client.put(ImageCategory.CHARACTER, ID, new byte[]{1}))
                    .isInstanceOf(ImageRejectedException.class)
                    .extracting("code").isEqualTo(c[1]);
            server.verify();
        }
    }

    @Test
    void gu15_errores5xxSeReintentanYDespuesFallan() {
        server.expect(ExpectedCount.times(3), requestTo(URL + "?visibility=signed")).andRespond(withServerError());
        assertThatThrownBy(() -> client.put(ImageCategory.CHARACTER, ID, new byte[]{1}))
                .isInstanceOf(ImageServiceUnavailableException.class);
        server.verify();
    }

    @Test
    void gu16_unReintentoQueFuncionaDevuelveElResultado() {
        server.expect(ExpectedCount.once(), requestTo(URL + "?visibility=signed")).andRespond(withServiceUnavailable());
        server.expect(ExpectedCount.once(), requestTo(URL + "?visibility=signed"))
                .andRespond(withSuccess(body(ID, "webp", true), MediaType.APPLICATION_JSON));
        assertThat(client.put(ImageCategory.CHARACTER, ID, new byte[]{1}).width()).isEqualTo(640);
        server.verify();
    }

    @Test
    void gu17_unTimeoutDeProcesamientoNoSeReintenta() {
        server.expect(ExpectedCount.once(), requestTo(URL + "?visibility=signed"))
                .andRespond(withStatus(HttpStatus.SERVICE_UNAVAILABLE).contentType(MediaType.APPLICATION_JSON).body(error("timeout")));
        assertThatThrownBy(() -> client.put(ImageCategory.CHARACTER, ID, new byte[]{1}))
                .isInstanceOf(ImageServiceUnavailableException.class);
        server.verify();
    }

    @Test
    void gu18_respuestasInvalidasSeRechazan() {
        String other = "11111111-1111-4111-8111-111111111111";
        for (String bad : new String[]{body(other, "webp", true), body(ID, "png", true), body(ID, "webp", false), "{}"}) {
            server.reset();
            server.expect(requestTo(URL + "?visibility=signed")).andRespond(withSuccess(bad, MediaType.APPLICATION_JSON));
            assertThatThrownBy(() -> client.put(ImageCategory.CHARACTER, ID, new byte[]{1}))
                    .isInstanceOf(ImageServiceUnavailableException.class);
        }
    }

    @Test
    void gu19_borradoYConsulta() {
        server.expect(requestTo(URL)).andExpect(method(HttpMethod.DELETE)).andRespond(withNoContent());
        server.expect(requestTo(URL)).andExpect(method(HttpMethod.DELETE)).andRespond(withResourceNotFound());
        server.expect(requestTo(URL)).andExpect(method(HttpMethod.GET)).andRespond(withResourceNotFound());
        server.expect(requestTo("http://images/internal/images/users?olderThan=2026-01-01T00%3A00%3A00Z&limit=10"))
                .andRespond(withSuccess("{\"items\":[{\"id\":\"" + ID + "\"}]}", MediaType.APPLICATION_JSON));
        assertThat(client.delete(ImageCategory.CHARACTER, ID)).isTrue();
        assertThat(client.delete(ImageCategory.CHARACTER, ID)).isFalse();
        assertThat(client.get(ImageCategory.CHARACTER, ID)).isEmpty();
        assertThat(client.listOlderThan(ImageCategory.AVATAR, Instant.parse("2026-01-01T00:00:00Z"), 10)).containsExactly(ID);
        server.verify();
    }

    @Test
    void gu20_errorDeRedSeReintenta() {
        server.expect(ExpectedCount.times(3), requestTo(URL)).andRespond(withException(new IOException("conexión rechazada")));
        assertThatThrownBy(() -> client.delete(ImageCategory.CHARACTER, ID)).isInstanceOf(ImageServiceUnavailableException.class);
        server.verify();
    }

    @Test
    void gu21_unServicioQueNoRespondeCortaPorTimeout() throws Exception {
        HttpServer slow = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        slow.setExecutor(Executors.newCachedThreadPool());
        slow.createContext("/", exchange -> {
            try {
                Thread.sleep(5_000);
            } catch (InterruptedException ignored) {
                Thread.currentThread().interrupt();
            }
            exchange.close();
        });
        slow.start();
        try {
            var factory = new JdkClientHttpRequestFactory(HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(1)).build());
            factory.setReadTimeout(Duration.ofMillis(300));
            var rest = RestClient.builder().baseUrl("http://127.0.0.1:" + slow.getAddress().getPort()).requestFactory(factory).build();
            var timeoutClient = new HttpImageServiceClient(rest, 2, Duration.ZERO);
            long start = System.nanoTime();
            assertThatThrownBy(() -> timeoutClient.get(ImageCategory.AVATAR, ID)).isInstanceOf(ImageServiceUnavailableException.class);
            assertThat(Duration.ofNanos(System.nanoTime() - start)).isLessThan(Duration.ofSeconds(3));
        } finally {
            slow.stop(0);
        }
    }
}
