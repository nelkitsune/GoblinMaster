package ar.utn.tup.goblinmaster.magic.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.Setter;

import java.util.Map;

/**
 * Alta o edición de un conjuro. Los textos van en {@code translations}, por idioma
 * ("es", "en"); alcanza con cargar uno.
 */
@Getter
@Setter
public class SpellRequest {

    @NotBlank(message = "{validation.spell.school.required}")
    private String schoolCode;

    private Long subschoolId;

    private Boolean spellResistance;
    private Boolean componentsV;
    private Boolean componentsS;
    private Boolean componentsM;
    private Boolean componentsF;
    private Boolean componentsDf;

    /** Código de clase → nivel del conjuro (0 a 9). */
    @NotNull(message = "{validation.spell.classLevels.required}")
    private Map<String, @NotNull @Min(0) @Max(9) Integer> classLevels;

    @NotEmpty(message = "{validation.translations.required}")
    private Map<String, @Valid SpellTextDto> translations;
}
