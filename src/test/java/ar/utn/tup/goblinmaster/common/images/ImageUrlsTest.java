package ar.utn.tup.goblinmaster.common.images;

import org.junit.jupiter.api.Test;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;

/** GU-04..07: qué URL va en las respuestas. */
class ImageUrlsTest {

    static ImagesProperties props() {
        return new ImagesProperties("http://localhost:3100", "t".repeat(40), "k1:" + "s".repeat(40), "/media",
                Duration.ofSeconds(2), Duration.ofSeconds(30), 3, false, false, Duration.ofHours(1));
    }

    private final ImagesProperties props = props();
    private final ImageUrls urls = new ImageUrls(new ImageUrlSigner(props), props);

    static Image active(ImageCategory category) {
        Image i = Image.pending(category, 1L, ImageSource.UPLOAD);
        i.stored(new ImageServiceClient.StoredImage(i.getUuid(), 10, 10, 100, 50));
        i.activate();
        return i;
    }

    @Test
    void gu04_publicaSinFirma() {
        Image i = active(ImageCategory.CAMPAIGN);
        assertThat(urls.url(i))
                .isEqualTo("/media/campaigns/" + i.getUuid() + "/standard");
        assertThat(urls.url(active(ImageCategory.AVATAR))).startsWith("/media/users/").doesNotContain("?");
    }

    @Test
    void gu05_personajeConFirma() {
        Image i = active(ImageCategory.CHARACTER);
        assertThat(urls.url(i))
                .startsWith("/media/characters/" + i.getUuid() + "/standard?exp=")
                .contains("&kid=k1&sig=");
    }

    @Test
    void gu06_sinImagenNoHayUrl() {
        assertThat(urls.url(null)).isNull();
    }

    @Test
    void gu07_unaImagenQueNoEstaActivaNoSeMuestra() {
        Image pending = Image.pending(ImageCategory.CAMPAIGN, 1L, ImageSource.UPLOAD);
        assertThat(urls.url(pending)).isNull();
        Image released = active(ImageCategory.CAMPAIGN);
        released.markDeletePending();
        assertThat(urls.url(released)).isNull();
    }
}
