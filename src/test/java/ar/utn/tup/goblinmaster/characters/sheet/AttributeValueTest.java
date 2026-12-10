package ar.utn.tup.goblinmaster.characters.sheet;

import ar.utn.tup.goblinmaster.common.exception.BadRequestException;
import org.junit.jupiter.api.Test;

import static ar.utn.tup.goblinmaster.characters.sheet.CharacterSheetService.normalizeValue;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** CS-U1: los valores de los atributos se validan y se guardan normalizados según su tipo. */
class AttributeValueTest {

    @Test
    void normalizaNumerosBooleanosYTexto() {
        assertThat(normalizeValue(AttributeValueType.NUMBER, " 18 ")).isEqualTo("18");
        assertThat(normalizeValue(AttributeValueType.NUMBER, "2,50")).isEqualTo("2.5");
        assertThat(normalizeValue(AttributeValueType.NUMBER, "-3")).isEqualTo("-3");
        assertThat(normalizeValue(AttributeValueType.BOOLEAN, "TRUE")).isEqualTo("true");
        assertThat(normalizeValue(AttributeValueType.TEXT, "  Leal al rey ")).isEqualTo("Leal al rey");
    }

    @Test
    void rechazaValoresQueNoCoincidenConElTipo() {
        assertThatThrownBy(() -> normalizeValue(AttributeValueType.NUMBER, "mucho")).isInstanceOf(BadRequestException.class);
        assertThatThrownBy(() -> normalizeValue(AttributeValueType.NUMBER, "")).isInstanceOf(BadRequestException.class);
        assertThatThrownBy(() -> normalizeValue(AttributeValueType.BOOLEAN, "sí")).isInstanceOf(BadRequestException.class);
    }
}
