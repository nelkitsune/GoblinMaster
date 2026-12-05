package ar.utn.tup.goblinmaster.campaigns.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record JoinByCodeRequest(
        @NotBlank(message = "Ingresá el código de invitación")
        @Size(max = 16, message = "El código no es válido")
        String code
) {}
