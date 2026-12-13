package ar.utn.tup.goblinmaster.common.images;

import ar.utn.tup.goblinmaster.support.AbstractIntegrationTest;
import ar.utn.tup.goblinmaster.support.FakeImageServiceClient;
import ar.utn.tup.goblinmaster.support.TestApi.TestUser;
import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataAccessException;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import org.springframework.transaction.PlatformTransactionManager;

import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import static ar.utn.tup.goblinmaster.support.TestApi.PASSWORD;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Casos GI de docs/testing.md: subida, reemplazo, permisos, URL, baja y barrido de imágenes (V60). */
class ImageUploadIT extends AbstractIntegrationTest {

    private static final byte[] PNG = {(byte) 0x89, 'P', 'N', 'G', '\r', '\n', 0x1a, '\n', 0, 0, 0, 13, 'I', 'H', 'D', 'R'};

    @Autowired
    FakeImageServiceClient fake;
    @Autowired
    ImageStorageService storage;
    @Autowired
    ImageRepository images;
    @Autowired
    ImageUrls urls;
    @Autowired
    PlatformTransactionManager txManager;

    @AfterEach
    void resetFake() {
        fake.reset();
    }

    // ------------------------------------------------------------------ helpers

    private ResultActions upload(String url, TestUser as) throws Exception {
        var req = MockMvcRequestBuilders.multipart(url).file(new MockMultipartFile("file", "a.png", "image/png", PNG));
        return api.perform(req, as, null);
    }

    private static String uuidOf(String url) {
        // /media/{carpeta}/{uuid}/standard[?…]
        return url.split("/")[3];
    }

    private Map<String, Object> row(String uuid) {
        return jdbc.queryForMap("SELECT * FROM images WHERE uuid = ?", uuid);
    }

    private int liveImagesOf(TestUser u) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM images WHERE owner_user_id = ? AND status <> 'DELETED'",
                Integer.class, u.id());
    }

    private long character(TestUser as, long campaignId, Map<String, Object> extra) throws Exception {
        Map<String, Object> body = new HashMap<>(Map.of("name", "PJ " + as.username(), "maxHp", 12, "baseInitiative", 2));
        body.putAll(extra);
        long id = api.read(api.post("/api/characters", as, body).andExpect(status().isCreated())).get("id").asLong();
        api.post("/api/characters/" + id + "/campaigns/" + campaignId, as, null).andExpect(status().isNoContent());
        return id;
    }

    // ------------------------------------------------------------------ casos

    @Test
    void GI01_avatarPublicoQueSeVeEnElPerfil() throws Exception {
        TestUser u = api.register();
        String url = api.read(upload("/api/users/me/avatar", u).andExpect(status().isOk())).get("avatarUrl").asText();
        assertThat(url).matches("/media/users/[0-9a-f-]{36}/standard");
        String uuid = uuidOf(url);

        Map<String, Object> r = row(uuid);
        assertThat(r.get("status")).isEqualTo("ACTIVE");
        assertThat(r.get("visibility")).isEqualTo("PUBLIC");
        assertThat(((Number) r.get("owner_user_id")).longValue()).isEqualTo(u.id());
        assertThat(r.get("width")).isEqualTo(640);
        assertThat(jdbc.queryForObject("SELECT avatar_image_id FROM users WHERE id = ?", Long.class, u.id()))
                .isEqualTo(((Number) r.get("id")).longValue());
        assertThat(fake.has(uuid)).isTrue();

        api.get("/auth/me", u).andExpect(jsonPath("$.avatarUrl").value(url));
        api.get("/api/users/me", u).andExpect(jsonPath("$.avatar_url").value(url));
    }

    @Test
    void GI02_reemplazarBorraLaAnteriorDelServicio() throws Exception {
        TestUser u = api.register();
        String first = uuidOf(api.read(upload("/api/users/me/avatar", u)).get("avatarUrl").asText());
        String second = uuidOf(api.read(upload("/api/users/me/avatar", u)).get("avatarUrl").asText());

        assertThat(second).isNotEqualTo(first);
        assertThat(row(first).get("status")).isEqualTo("DELETED");
        assertThat(row(first).get("deleted_at")).isNotNull();
        assertThat(fake.has(first)).isFalse();
        assertThat(row(second).get("status")).isEqualTo("ACTIVE");
        assertThat(liveImagesOf(u)).isEqualTo(1);
    }

    @Test
    void GI03_portadaSoloDelDirectorYConCampanaActiva() throws Exception {
        TestUser dm = api.register();
        TestUser player = api.register();
        JsonNode c = api.createCampaign(dm);
        api.join(player, c);
        long id = c.get("id").asLong();

        upload("/api/campaigns/" + id + "/image", player).andExpect(status().isForbidden());
        assertThat(liveImagesOf(player)).isZero();

        String url = api.read(upload("/api/campaigns/" + id + "/image", dm).andExpect(status().isOk())).get("imageUrl").asText();
        assertThat(url).matches("/media/campaigns/[0-9a-f-]{36}/standard");
        api.get("/api/campaigns/" + id, player).andExpect(jsonPath("$.imageUrl").value(url));

        api.patch("/api/campaigns/" + id, dm, Map.of("active", false)).andExpect(status().isOk());
        int before = liveImagesOf(dm);
        upload("/api/campaigns/" + id + "/image", dm).andExpect(status().isConflict());
        assertThat(liveImagesOf(dm)).isEqualTo(before);
    }

    @Test
    void GI04_imagenDePersonajeConUrlFirmadaYSoloParaQuienPuedeEditarlo() throws Exception {
        TestUser dm = api.register();
        TestUser player = api.register();
        TestUser stranger = api.register();
        JsonNode c = api.createCampaign(dm);
        api.join(player, c);
        long id = c.get("id").asLong();
        long pj = character(player, id, Map.of("userId", player.id()));

        upload("/api/characters/" + pj + "/image", stranger).andExpect(status().is4xxClientError());
        assertThat(liveImagesOf(stranger)).isZero();

        String url = api.read(upload("/api/characters/" + pj + "/image", player).andExpect(status().isOk())).get("imageUrl").asText();
        assertThat(url).matches("/media/characters/[0-9a-f-]{36}/standard\\?exp=\\d+&kid=t1&sig=[A-Za-z0-9_-]{43}");
        assertThat(row(uuidOf(url)).get("visibility")).isEqualTo("SIGNED");

        api.get("/api/campaigns/" + id + "/characters/" + pj, dm).andExpect(jsonPath("$.imageUrl").value(url));
        api.get("/api/campaigns/" + id + "/characters", dm).andExpect(jsonPath("$[0].imageUrl").value(url));
        api.get("/api/characters/" + pj, player).andExpect(jsonPath("$.imageUrl").value(url));
    }

    @Test
    void GI05_unPnjOcultoNoLeDaSuUrlAlJugador() throws Exception {
        TestUser dm = api.register();
        TestUser player = api.register();
        JsonNode c = api.createCampaign(dm);
        api.join(player, c);
        long id = c.get("id").asLong();
        long npc = character(dm, id, Map.of("isNpc", true, "name", "Espía"));
        String uuid = uuidOf(api.read(upload("/api/characters/" + npc + "/image", dm).andExpect(status().isOk()))
                .get("imageUrl").asText());

        String list = api.get("/api/campaigns/" + id + "/characters", player).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertThat(list).doesNotContain(uuid);
        api.get("/api/campaigns/" + id + "/characters/" + npc, player).andExpect(status().isNotFound());

        api.patch("/api/campaigns/" + id + "/characters/" + npc + "/visibility", dm, Map.of("visibleToPlayers", true))
                .andExpect(status().isNoContent());
        api.get("/api/campaigns/" + id + "/characters/" + npc, player)
                .andExpect(jsonPath("$.imageUrl").value(containsString(uuid + "/standard?exp=")));
    }

    @Test
    void GI06_unArchivoRechazadoPorElServicioDa400YNoQuedaNada() throws Exception {
        TestUser u = api.register();
        fake.rejectNextUploadsWith("invalid_dimensions");
        upload("/api/users/me/avatar", u).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(containsString("8000")));
        assertThat(liveImagesOf(u)).isZero();
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM images WHERE owner_user_id = ? AND status = 'DELETED'",
                Integer.class, u.id())).isEqualTo(1);

        // Lo que Spring ya sabe que no es una imagen ni llega al servicio.
        var svg = MockMvcRequestBuilders.multipart("/api/users/me/avatar")
                .file(new MockMultipartFile("file", "a.svg", "image/png", "<svg/>".getBytes()));
        api.perform(svg, u, null).andExpect(status().isBadRequest());
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM images WHERE owner_user_id = ?", Integer.class, u.id())).isEqualTo(1);
    }

    @Test
    void GI07_servicioCaidoDa503YElBarridoLimpiaLaSubidaAMedias() throws Exception {
        TestUser u = api.register();
        fake.setDown(true);
        upload("/api/users/me/avatar", u).andExpect(status().isServiceUnavailable());
        String uuid = jdbc.queryForObject("SELECT uuid FROM images WHERE owner_user_id = ?", String.class, u.id());
        assertThat(row(uuid).get("status")).isEqualTo("PENDING");
        assertThat(jdbc.queryForObject("SELECT avatar_image_id FROM users WHERE id = ?", Long.class, u.id())).isNull();

        fake.setDown(false);
        storage.sweep(); // todavía no pasó el margen de 1 h
        assertThat(row(uuid).get("status")).isEqualTo("PENDING");
        jdbc.update("UPDATE images SET updated_at = NOW(6) - INTERVAL 2 HOUR WHERE uuid = ?", uuid);
        storage.sweep();
        assertThat(row(uuid).get("status")).isEqualTo("DELETED");
    }

    @Test
    void GI08_sinImagenNoHayUrlYLasColumnasDeCloudinaryYaNoExisten() throws Exception {
        TestUser dm = api.register();
        long id = api.createCampaign(dm).get("id").asLong();
        api.get("/api/campaigns/" + id, dm).andExpect(jsonPath("$.imageUrl").doesNotExist());

        String url = api.read(upload("/api/campaigns/" + id + "/image", dm)).get("imageUrl").asText();
        api.get("/api/campaigns/" + id, dm).andExpect(jsonPath("$.imageUrl").value(url));
        // V62 borró las columnas de Cloudinary.
        assertThat(jdbc.queryForObject("""
                SELECT COUNT(*) FROM information_schema.columns
                WHERE table_schema = DATABASE() AND table_name IN ('users', 'campaigns', 'characters')
                  AND column_name IN ('avatar_url', 'avatar_public_id', 'image_url', 'image_public_id')""",
                Integer.class)).isZero();
    }

    @Test
    void GI09_laBajaDeCuentaBorraElAvatar() throws Exception {
        TestUser u = api.register();
        String uuid = uuidOf(api.read(upload("/api/users/me/avatar", u)).get("avatarUrl").asText());
        api.perform(MockMvcRequestBuilders.delete("/api/users/me"), u, Map.of("password", PASSWORD))
                .andExpect(status().isNoContent());
        assertThat(jdbc.queryForObject("SELECT avatar_image_id FROM users WHERE id = ?", Long.class, u.id())).isNull();
        assertThat(row(uuid).get("status")).isEqualTo("DELETED");
        assertThat(fake.has(uuid)).isFalse();
    }

    @Test
    void GI10_unBorradoQueFallaQuedaPendienteYElBarridoLoReintenta() throws Exception {
        TestUser u = api.register();
        String first = uuidOf(api.read(upload("/api/users/me/avatar", u)).get("avatarUrl").asText());
        fake.setDeleteDown(true);
        upload("/api/users/me/avatar", u).andExpect(status().isOk());
        assertThat(row(first).get("status")).isEqualTo("DELETE_PENDING");
        assertThat(row(first).get("delete_attempts")).isEqualTo(1);
        assertThat(fake.has(first)).isTrue();

        fake.setDeleteDown(false);
        storage.sweep();
        assertThat(row(first).get("status")).isEqualTo("DELETED");
        assertThat(fake.has(first)).isFalse();
    }

    @Test
    void GI11_elBarridoDeHuerfanasSoloBorraLoQueLaBaseNoConoce() throws Exception {
        TestUser u = api.register();
        String live = uuidOf(api.read(upload("/api/users/me/avatar", u)).get("avatarUrl").asText());
        Instant old = Instant.now().minus(Duration.ofHours(3));
        fake.plant(ImageCategory.AVATAR, live, old); // archivo viejo pero en uso
        String orphan = UUID.randomUUID().toString();
        fake.plant(ImageCategory.AVATAR, orphan, old);
        String recent = UUID.randomUUID().toString();
        fake.plant(ImageCategory.AVATAR, recent, Instant.now()); // puede ser una subida en curso

        // Con el barrido de huérfanas apagado (valor por defecto) no se borra nada.
        storage.sweep();
        assertThat(fake.has(orphan)).isTrue();

        var p = ImageUrlsTest.props();
        var enabled = new ImagesProperties(p.serviceUrl(), p.serviceToken(), p.signingKeys(), p.publicPath(),
                p.connectTimeout(), p.readTimeout(), 1, true, true, Duration.ofHours(1));
        new ImageStorageService(images, fake, urls, enabled, txManager).sweep();
        assertThat(fake.has(orphan)).isFalse();
        assertThat(fake.has(live)).isTrue();
        assertThat(fake.has(recent)).isTrue();
    }

    @Test
    void GI12_siLaAsignacionFallaLaImagenNuevaSeDescarta() throws Exception {
        TestUser u = api.register();
        var file = new MockMultipartFile("file", "a.png", "image/png", PNG);
        assertThatThrownBy(() -> storage.replace(file, ImageCategory.AVATAR, u.id(), image -> {
            throw new IllegalStateException("sin permiso (simulado)");
        })).isInstanceOf(IllegalStateException.class);
        String uuid = jdbc.queryForObject("SELECT uuid FROM images WHERE owner_user_id = ?", String.class, u.id());
        assertThat(row(uuid).get("status")).isEqualTo("DELETED");
        assertThat(row(uuid).get("width")).isNull(); // la transacción del dominio se deshizo entera
        assertThat(fake.has(uuid)).isFalse();
    }

    @Test
    void GI13_restriccionesDeV60() throws Exception {
        String a = UUID.randomUUID().toString();
        assertThatThrownBy(() -> jdbc.update(
                "INSERT INTO images (uuid, category, visibility, status) VALUES (?, 'AVATAR', 'PUBLIC', 'ACTIVE')", a))
                .isInstanceOf(DataAccessException.class);
        assertThatThrownBy(() -> jdbc.update(
                "INSERT INTO images (uuid, category, visibility, status) VALUES (?, 'AVATAR', 'PUBLIC', 'DELETED')", a))
                .isInstanceOf(DataAccessException.class);
        assertThatThrownBy(() -> jdbc.update(
                "INSERT INTO images (uuid, category, visibility, status) VALUES ('no-es-uuid', 'AVATAR', 'PUBLIC', 'PENDING')"))
                .isInstanceOf(DataAccessException.class);

        // Una imagen pertenece a una sola entidad, y no se puede borrar mientras está en uso.
        TestUser u = api.register();
        TestUser other = api.register();
        String uuid = uuidOf(api.read(upload("/api/users/me/avatar", u)).get("avatarUrl").asText());
        long imageId = ((Number) row(uuid).get("id")).longValue();
        assertThatThrownBy(() -> jdbc.update("UPDATE users SET avatar_image_id = ? WHERE id = ?", imageId, other.id()))
                .isInstanceOf(DataAccessException.class);
        assertThatThrownBy(() -> jdbc.update("DELETE FROM images WHERE id = ?", imageId))
                .isInstanceOf(DataAccessException.class);
    }
}
