package ar.utn.tup.goblinmaster.magic.dto;

import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Textos de un conjuro en un idioma. Se usa al crear o editar (dentro de
 * {@link SpellRequest#getTranslations()}) y al leer las traducciones para un formulario.
 */
@Getter @Setter @NoArgsConstructor @AllArgsConstructor
public class SpellTextDto {
    @Size(max = 255, message = "{validation.name.size}") private String name;
    @Size(max = 128, message = "{validation.field.size}") private String castingTime;
    @Size(max = 255, message = "{validation.field.size}") private String rangeText;
    @Size(max = 255, message = "{validation.field.size}") private String areaText;
    @Size(max = 255, message = "{validation.field.size}") private String durationText;
    @Size(max = 255, message = "{validation.field.size}") private String savingThrow;
    @Size(max = 512, message = "{validation.field.size}") private String target;
    @Size(max = 1024, message = "{validation.field.size}") private String materialDesc;
    @Size(max = 1024, message = "{validation.field.size}") private String focusDesc;
    @Size(max = 1024, message = "{validation.field.size}") private String divineFocusDesc;
    @Size(max = 512, message = "{validation.summary.size}") private String summary;
    @Size(max = 50000, message = "{validation.field.size}") private String description;
    @Size(max = 255, message = "{validation.field.size}") private String source;
}
