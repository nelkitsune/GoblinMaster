package ar.utn.tup.goblinmaster.treasury.dto;

import jakarta.validation.constraints.NotNull;

public record SettingsRequest(
        @NotNull(message = "{validation.treasury.playersCanTransfer.required}") Boolean playersCanTransfer
) {}
