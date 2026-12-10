package ar.utn.tup.goblinmaster.campaigns.encounter.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;

/**
 * Estado completo del combate. {@code version} es la que el cliente cargó (null si el combate es
 * nuevo): si no coincide con la guardada, la respuesta es 409.
 */
public record EncounterRequest(
        Long version,
        @NotNull(message = "{validation.encounter.round.range}")
        @Min(value = 1, message = "{validation.encounter.round.range}")
        @Max(value = 100_000, message = "{validation.encounter.round.range}")
        Integer round,
        @NotNull(message = "{validation.encounter.combatants.size}")
        @Size(max = 100, message = "{validation.encounter.combatants.size}")
        List<@Valid @NotNull CombatantRequest> combatants
) {}
