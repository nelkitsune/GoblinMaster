package ar.utn.tup.goblinmaster.feats.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import lombok.Getter;
import lombok.Setter;

import java.util.List;

@Getter
@Setter
public class PrereqGroupRequest {
    @Min(0)
    private int groupIndex;

    @Valid
    private List<PrereqConditionRequest> conditions;
}
