package ar.utn.tup.goblinmaster.campaigns.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record JoinByCodeRequest(
        @NotBlank(message = "{validation.joinCode.required}")
        @Size(max = 16, message = "{validation.joinCode.invalid}")
        String code
) {}
