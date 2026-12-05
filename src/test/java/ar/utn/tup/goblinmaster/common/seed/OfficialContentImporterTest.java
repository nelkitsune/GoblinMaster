package ar.utn.tup.goblinmaster.common.seed;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class OfficialContentImporterTest {

    @Test
    void replaceDejaExactamenteLosIdiomasDelArchivo() {
        Map<String, String> target = new HashMap<>(Map.of("es", "viejo", "en", "old"));
        OfficialContentImporter.replace(target, Map.of("es", "nuevo"));
        assertThat(target).containsExactly(Map.entry("es", "nuevo"));
    }

    /** El archivo generado se puede leer y cumple lo mínimo que espera el importador. */
    @Test
    void elArchivoDeContenidoOficialEsValido() throws Exception {
        OfficialContentImporter importer = new OfficialContentImporter(new ObjectMapper(),
                null, null, null, null, null, null, null, null, null);
        OfficialContent content = importer.read();
        assertThat(content.spells()).isNotEmpty().allSatisfy(s -> {
            assertThat(s.externalId()).isNotBlank();
            assertThat(s.classLevels()).isNotEmpty();
            assertThat(s.translations().get("es").getName()).isNotBlank();
            assertThat(s.translations().get("en").getName()).isNotBlank();
        });
        assertThat(content.feats()).isNotEmpty().allSatisfy(f ->
                assertThat(f.translations()).containsKeys("es", "en"));
        assertThat(content.rules()).isNotEmpty().allSatisfy(r ->
                assertThat(r.translations().get("es").getDescription()).isNotBlank());
    }
}
