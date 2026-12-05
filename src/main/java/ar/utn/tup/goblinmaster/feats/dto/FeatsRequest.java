package ar.utn.tup.goblinmaster.feats.dto;

import ar.utn.tup.goblinmaster.feats.entity.Feats;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

import java.util.List;

@Getter
@Setter
public class FeatsRequest {
    @NotBlank(message = "Ingresá un nombre")
    @Size(max = 255)
    private String name;

    @NotBlank(message = "Ingresá el nombre original")
    @Size(max = 255)
    private String originalName;

    @NotBlank(message = "Ingresá un código")
    @Size(max = 255)
    private String code;

    @NotBlank(message = "Ingresá la fuente")
    @Size(max = 255)
    private String source;

    @NotBlank(message = "Ingresá el beneficio")
    private String benefit;

    @Size(max = 255, message = "El campo especial admite hasta 255 caracteres")
    private String special;

    private String descripcion;

    /** Se usa el primer valor: una dote tiene un único tipo. */
    private List<Feats.Tipo> tipo;

    @Valid
    private List<PrereqGroupRequest> prereqGroups;

    /** Solo ADMIN puede crear dotes oficiales. */
    private Boolean official;

    private String normal;
}
