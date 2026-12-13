package ar.utn.tup.goblinmaster.common.images;

import ar.utn.tup.goblinmaster.common.exception.BadRequestException;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;

import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** GU-08..10: primera barrera antes de llamar al servicio. */
class ImageFileValidatorTest {

    static final byte[] PNG = {(byte) 0x89, 'P', 'N', 'G', '\r', '\n', 0x1a, '\n', 0, 0, 0, 13};
    static final byte[] JPEG = {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0};
    static final byte[] WEBP = {'R', 'I', 'F', 'F', 0, 0, 0, 0, 'W', 'E', 'B', 'P'};

    private static MockMultipartFile file(String contentType, byte[] data) {
        return new MockMultipartFile("file", "a", contentType, data);
    }

    @Test
    void gu08_aceptaJpegPngYWebpPorSuFirma() {
        assertThat(ImageFileValidator.read(file("image/png", PNG))).isEqualTo(PNG);
        assertThat(ImageFileValidator.read(file("image/jpeg", JPEG))).isEqualTo(JPEG);
        // El Content-Type del cliente no cuenta: decide la firma.
        assertThat(ImageFileValidator.read(file("application/octet-stream", WEBP))).isEqualTo(WEBP);
    }

    @Test
    void gu09_rechazaVacioYMasDe5Mb() {
        assertThatThrownBy(() -> ImageFileValidator.read(file("image/png", new byte[0]))).isInstanceOf(BadRequestException.class);
        byte[] big = new byte[(int) ImageFileValidator.MAX_BYTES + 1];
        System.arraycopy(PNG, 0, big, 0, PNG.length);
        assertThatThrownBy(() -> ImageFileValidator.read(file("image/png", big))).isInstanceOf(BadRequestException.class);
        assertThatThrownBy(() -> ImageFileValidator.read(null)).isInstanceOf(BadRequestException.class);
    }

    @Test
    void gu10_rechazaSvgGifYTextoAunqueDiganSerPng() {
        byte[] svg = "<svg xmlns='http://www.w3.org/2000/svg'/>".getBytes(StandardCharsets.UTF_8);
        byte[] gif = "GIF89a....".getBytes(StandardCharsets.US_ASCII);
        for (byte[] data : new byte[][]{svg, gif, "hola".getBytes(StandardCharsets.UTF_8), {(byte) 0x89, 'P'}}) {
            assertThatThrownBy(() -> ImageFileValidator.read(file("image/png", data))).isInstanceOf(BadRequestException.class);
        }
    }
}
