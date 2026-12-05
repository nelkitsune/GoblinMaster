package ar.utn.tup.goblinmaster.feats.dto;

import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Textos de una dote en un idioma. Se usa al crear o editar (dentro de
 * {@link FeatsRequest#getTranslations()}) y al leer las traducciones para un formulario.
 */
@Getter @Setter @NoArgsConstructor @AllArgsConstructor
public class FeatTextDto {
    @Size(max = 255, message = "{validation.name.size}") private String name;
    @Size(max = 16000, message = "{validation.field.size}") private String description;
    @Size(max = 16000, message = "{validation.field.size}") private String prerequisitesText;
    @Size(max = 16000, message = "{validation.field.size}") private String benefit;
    @Size(max = 16000, message = "{validation.field.size}") private String normal;
    @Size(max = 16000, message = "{validation.field.size}") private String special;
    @Size(max = 255, message = "{validation.field.size}") private String source;
}
