package ar.utn.tup.goblinmaster.common.images;

import ar.utn.tup.goblinmaster.support.AbstractIntegrationTest;
import ar.utn.tup.goblinmaster.support.FakeImageServiceClient;
import ar.utn.tup.goblinmaster.support.TestApi.TestUser;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** GI-14: control de imágenes después de restaurar un backup (--check-images). */
class ImageCheckIT extends AbstractIntegrationTest {

    private static final byte[] PNG = {(byte) 0x89, 'P', 'N', 'G', '\r', '\n', 0x1a, '\n', 0, 0, 0, 13, 'I', 'H', 'D', 'R'};

    @Autowired
    ImageCheckCommand command;
    @Autowired
    FakeImageServiceClient fake;

    private String uploadAvatar(TestUser u) throws Exception {
        var req = MockMvcRequestBuilders.multipart("/api/users/me/avatar").file(new MockMultipartFile("file", "a.png", "image/png", PNG));
        String url = api.read(api.perform(req, u, null).andExpect(status().isOk())).get("avatarUrl").asText();
        return url.split("/")[3];
    }

    @Test
    void GI14_informaLasActivasQueFaltanEnElServicio_sinCambiarNada() throws Exception {
        String present = uploadAvatar(api.register());
        String lost = uploadAvatar(api.register());
        fake.delete(ImageCategory.AVATAR, lost); // como una copia de imágenes más vieja que la base

        var result = command.check();
        assertThat(result.checked()).isGreaterThanOrEqualTo(2);
        assertThat(result.missing()).contains("users/" + lost).doesNotContain("users/" + present);
        // Solo lee: la fila sigue ACTIVE.
        assertThat(jdbc.queryForObject("SELECT status FROM images WHERE uuid = ?", String.class, lost)).isEqualTo("ACTIVE");

        // Sin la opción, el comando no hace nada.
        command.run(new DefaultApplicationArguments("--migrate-images-limit=1"));
    }
}
