package ar.utn.tup.goblinmaster.feats.dto;

import ar.utn.tup.goblinmaster.feats.entity.Feats;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

import java.util.List;
import java.util.Map;

/**
 * Alta o edición de una dote. Los textos van en {@code translations}, por idioma
 * ("es", "en"); alcanza con cargar uno.
 */
@Getter
@Setter
public class FeatsRequest {

    @NotBlank(message = "{validation.code.required}")
    @Size(max = 255)
    private String code;

    /** Se usa el primer valor: una dote tiene un único tipo. */
    private List<Feats.Tipo> tipo;

    @Valid
    private List<PrereqGroupRequest> prereqGroups;

    /** Solo ADMIN puede crear dotes oficiales. */
    private Boolean official;

    @NotEmpty(message = "{validation.translations.required}")
    private Map<String, @Valid FeatTextDto> translations;
}
