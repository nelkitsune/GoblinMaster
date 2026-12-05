package ar.utn.tup.goblinmaster.common.cloudinary;

import com.cloudinary.Cloudinary;
import com.cloudinary.Uploader;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/** US-05: validación de las imágenes antes de subirlas a Cloudinary. */
class CloudinaryServiceTest {

    private static final byte[] PNG = {(byte) 0x89, 'P', 'N', 'G', '\r', '\n', 0x1a, '\n', 0, 0, 0, 13};

    private final Cloudinary cloudinary = mock(Cloudinary.class);
    private final Uploader uploader = mock(Uploader.class);
    private final CloudinaryService service = new CloudinaryService(cloudinary);

    @Test
    void rechazaUnArchivoVacio() {
        var file = new MockMultipartFile("file", "a.png", "image/png", new byte[0]);
        assertThatThrownBy(() -> service.uploadImage(file, "x")).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void rechazaMasDe5Mb() {
        var file = new MockMultipartFile("file", "a.png", "image/png", new byte[5 * 1024 * 1024 + 1]);
        assertThatThrownBy(() -> service.uploadImage(file, "x")).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void rechazaUnTipoNoPermitido() {
        var file = new MockMultipartFile("file", "a.gif", "image/gif", PNG);
        assertThatThrownBy(() -> service.uploadImage(file, "x")).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void subeUnPngValido() throws Exception {
        when(cloudinary.uploader()).thenReturn(uploader);
        when(uploader.upload(any(), any())).thenReturn(Map.of("secure_url", "https://res.cloudinary.com/x.png", "public_id", "x"));
        var result = service.uploadImage(new MockMultipartFile("file", "a.png", "image/png", PNG), "x");
        assertThat(result.secureUrl()).isEqualTo("https://res.cloudinary.com/x.png");
    }

    @Test
    void rechazaUnArchivoQueNoEsImagenAunqueDigaSerlo() {
        var file = new MockMultipartFile("file", "a.png", "image/png", "<script>alert(1)</script>".getBytes());
        assertThatThrownBy(() -> service.uploadImage(file, "x")).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void reconoceLasFirmasDeJpegPngYWebp() {
        byte[] jpeg = {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0, 0, 0};
        byte[] webp = {'R', 'I', 'F', 'F', 0, 0, 0, 0, 'W', 'E', 'B', 'P'};
        byte[] gifDisfrazado = {'G', 'I', 'F', '8', '9', 'a', 0, 0};
        assertThat(CloudinaryService.hasImageSignature(new MockMultipartFile("f", jpeg))).isTrue();
        assertThat(CloudinaryService.hasImageSignature(new MockMultipartFile("f", PNG))).isTrue();
        assertThat(CloudinaryService.hasImageSignature(new MockMultipartFile("f", webp))).isTrue();
        assertThat(CloudinaryService.hasImageSignature(new MockMultipartFile("f", gifDisfrazado))).isFalse();
    }
}
