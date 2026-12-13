package ar.utn.tup.goblinmaster.common.images;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;

/** GU-01..03: firma de URL compatible con el servicio de imágenes. */
class ImageUrlSignerTest {

    private static final byte[] SECRET = "clave-de-prueba-0123456789-abcdefghijkl".getBytes(StandardCharsets.UTF_8);

    @Test
    void gu01_firmaIgualQueElServicioNode() {
        // Vector calculado con node:crypto, igual que src/security/signedUrl.ts del servicio.
        String sig = ImageUrlSigner.sign(SECRET, "characters", "0f8fad5b-d9cb-469f-a165-70867728950e", 1_800_000_000L);
        assertThat(sig).isEqualTo("-kYolt3jJanl4x2baq71XiegT20bygENf-L53OuE8eM");
    }

    @Test
    void gu02_venceEntre12y24HorasYEsEstableDentroDeLaVentana() {
        long window = ImageUrlSigner.WINDOW_SECONDS;
        long start = 1_800_000_000L / window * window;
        for (long offset : new long[]{0, 1, window / 2, window - 1}) {
            long now = start + offset;
            var signer = new ImageUrlSigner(new ImagesProperties.SigningKey("k1", SECRET),
                    Clock.fixed(Instant.ofEpochSecond(now), ZoneOffset.UTC));
            long exp = signer.expiry();
            assertThat(exp - now).isGreaterThan(12 * 3600 - 1).isLessThanOrEqualTo(24 * 3600);
            assertThat(exp).isEqualTo(start + 2 * window); // la misma para toda la ventana
        }
    }

    @Test
    void gu03_queryConExpKidYFirmaBase64Url() {
        var signer = new ImageUrlSigner(new ImagesProperties.SigningKey("k1", SECRET),
                Clock.fixed(Instant.ofEpochSecond(1_800_000_000L), ZoneOffset.UTC));
        String q = signer.query(ImageCategory.CHARACTER, "0f8fad5b-d9cb-469f-a165-70867728950e");
        assertThat(q).matches(Pattern.compile("exp=\\d+&kid=k1&sig=[A-Za-z0-9_-]{43}"));
    }
}
