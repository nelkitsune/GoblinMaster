package ar.utn.tup.goblinmaster.common.images;

import org.junit.jupiter.api.Test;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** GU-11..12: la configuración se valida al arrancar. */
class ImagesPropertiesTest {

    private static final String TOKEN = "t".repeat(32);
    private static final String KEY = "k1:" + "s".repeat(32);

    private static ImagesProperties props(String url, String token, String keys) {
        return new ImagesProperties(url, token, keys, null, null, null, 0, true, false, null);
    }

    @Test
    void gu11_valoresPorDefectoYVariasClaves() {
        var p = props("http://images:3100/", TOKEN, "k2:" + "n".repeat(40) + ", " + KEY);
        assertThat(p.serviceUrl()).isEqualTo("http://images:3100");
        assertThat(p.publicPath()).isEqualTo("/media");
        assertThat(p.readTimeout()).isEqualTo(Duration.ofSeconds(30));
        assertThat(p.maxAttempts()).isEqualTo(3);
        assertThat(p.keys()).extracting(ImagesProperties.SigningKey::id).containsExactly("k2", "k1");
        assertThat(p.toString()).doesNotContain(TOKEN).doesNotContain("s".repeat(32));
    }

    @Test
    void gu12_rechazaSecretosCortosYConfiguracionMalEscrita() {
        assertThatThrownBy(() -> props("http://x", "corto", KEY)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> props("http://x", null, KEY)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> props("http://x", TOKEN, "k1:corto")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> props("http://x", TOKEN, "s".repeat(40))).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> props("http://x", TOKEN, KEY + "," + KEY)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> props("http://x", TOKEN, "")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> props("ftp://x", TOKEN, KEY)).isInstanceOf(IllegalArgumentException.class);
    }
}
