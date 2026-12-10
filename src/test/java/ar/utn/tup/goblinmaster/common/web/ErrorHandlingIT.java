package ar.utn.tup.goblinmaster.common.web;

import ar.utn.tup.goblinmaster.support.AbstractIntegrationTest;
import ar.utn.tup.goblinmaster.support.TestApi.TestUser;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

import java.util.Map;

import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** ER-06..09 (Etapa 5 de la reforma): pedidos mal formados que antes respondían 500. */
class ErrorHandlingIT extends AbstractIntegrationTest {

    @Test
    void ER06_contentTypeNoSoportadoDa415YAcceptImposibleDa406() throws Exception {
        TestUser u = api.register();
        api.perform(MockMvcRequestBuilders.post("/api/campaigns").contentType(MediaType.TEXT_PLAIN).content("hola"), u, null)
                .andExpect(status().isUnsupportedMediaType())
                .andExpect(jsonPath("$.message").isNotEmpty());
        api.perform(MockMvcRequestBuilders.get("/api/campaigns").accept("text/csv"), u, null)
                .andExpect(status().isNotAcceptable());
    }

    @Test
    void ER07_lasSubidasSinMultipartOSinArchivoNoDan500() throws Exception {
        TestUser u = api.register();
        long campaign = api.createCampaign(u).get("id").asLong();
        long character = api.read(api.post("/api/characters", u, Map.of("name", "Imagen", "maxHp", 5, "baseInitiative", 0))).get("id").asLong();
        for (String url : new String[]{"/api/campaigns/" + campaign + "/image", "/api/users/me/avatar", "/api/characters/" + character + "/image"}) {
            // JSON donde se espera multipart.
            api.post(url, u, Map.of("file", "x")).andExpect(status().isUnsupportedMediaType());
            // Multipart sin el campo file.
            MockMultipartFile other = new MockMultipartFile("otro", "a.png", "image/png", new byte[]{1, 2, 3});
            api.perform(MockMvcRequestBuilders.multipart(url).file(other), u, null).andExpect(status().isBadRequest());
        }
    }

    @Test
    void ER08_ordenarPorUnaPropiedadInexistenteDa400() throws Exception {
        TestUser u = api.register();
        long campaign = api.createCampaign(u).get("id").asLong();
        api.get("/api/campaigns/" + campaign + "/xp-logs?sort=noExiste,desc", u).andExpect(status().isBadRequest());
        api.get("/api/campaigns/" + campaign + "/xp-logs?sort=createdAt,desc", u).andExpect(status().isOk());
    }
}
