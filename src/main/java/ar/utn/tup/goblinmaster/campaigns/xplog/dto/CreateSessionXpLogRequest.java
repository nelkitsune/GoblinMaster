package ar.utn.tup.goblinmaster.campaigns.xplog.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record CreateSessionXpLogRequest(
        @NotNull(message = "Indicá la experiencia obtenida")
        @Min(value = 0, message = "La experiencia no puede ser negativa")
        @Max(value = 10_000_000, message = "La experiencia es demasiado alta")
        Integer xpGained,
        @Size(max = 5000, message = "La descripción admite hasta 5000 caracteres") String description,
        @NotBlank(message = "Incluí al menos un participante")
        @Size(max = 2000, message = "La lista de participantes es demasiado larga")
        String participantsText
) {}
