package ar.utn.tup.goblinmaster.common.i18n;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class LocalizedTest {

    record Text(String name, String body) {}

    @Test
    void usaElIdiomaPedidoYCompletaCamposVaciosConElOtro() {
        Map<String, Text> tr = Map.of("es", new Text("Bola de fuego", " "), "en", new Text("Fireball", "Boom"));
        Localized<Text> t = Localized.of(tr, "es");
        assertThat(t.locale()).isEqualTo("es");
        assertThat(t.text(Text::name)).isEqualTo("Bola de fuego");
        assertThat(t.text(Text::body)).isEqualTo("Boom");
        assertThat(t.otherText(Text::name)).isEqualTo("Fireball");
    }

    @Test
    void siFaltaElIdiomaPedidoUsaElOtroYLoInforma() {
        Localized<Text> t = Localized.of(Map.of("es", new Text("Solo español", null)), "en");
        assertThat(t.locale()).isEqualTo("es");
        assertThat(t.text(Text::name)).isEqualTo("Solo español");
        assertThat(t.otherText(Text::name)).isNull();
    }

    @Test
    void idiomaNoSoportadoCaeEnEspanol() {
        Map<String, Text> tr = Map.of("es", new Text("Hola", null), "en", new Text("Hello", null));
        assertThat(Localized.of(tr, "fr").text(Text::name)).isEqualTo("Hola");
    }

    @Test
    void availableListaSoloTraduccionesConNombre() {
        Map<String, Text> tr = Map.of("en", new Text("Fireball", null), "es", new Text("", "x"));
        assertThat(Localized.available(tr, Text::name)).isEqualTo(List.of("en"));
    }
}
