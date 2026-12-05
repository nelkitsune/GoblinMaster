package ar.utn.tup.goblinmaster.feats.dto;

import ar.utn.tup.goblinmaster.feats.entity.PrereqCondition.PrereqKind;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class PrereqConditionRequest {
    @NotNull(message = "{validation.prereq.kind.required}")
    private PrereqKind kind;
    /** Dote requerida cuando kind = FEAT. */
    private Long featId;
    /** Atributo, clase, habilidad, alineamiento, etc. */
    @Size(max = 255)
    private String target;
    /** Valor numérico: puntuación, BAB, nivel, rangos. */
    private Integer intValue;
}
