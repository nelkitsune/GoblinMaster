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
    private String description;
    private String prerequisitesText;
    private String benefit;
    private String normal;
    private String special;
    @Size(max = 255, message = "{validation.field.size}") private String source;
}
