package ar.utn.tup.goblinmaster.campaigns.xplog.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record CreateSessionXpLogRequest(
        @NotNull(message = "{validation.xp.required}")
        @Min(value = 0, message = "{validation.xp.min}")
        @Max(value = 10_000_000, message = "{validation.xp.max}")
        Integer xpGained,
        @Size(max = 5000, message = "{validation.xp.description.size}") String description,
        @NotBlank(message = "{validation.xp.participants.required}")
        @Size(max = 2000, message = "{validation.xp.participants.size}")
        String participantsText
) {}
