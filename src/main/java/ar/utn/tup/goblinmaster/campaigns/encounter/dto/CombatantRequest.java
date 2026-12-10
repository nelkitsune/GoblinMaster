package ar.utn.tup.goblinmaster.campaigns.encounter.dto;

import ar.utn.tup.goblinmaster.campaigns.encounter.CombatantKind;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** Un combatiente tal como lo manda el gestor. La posición es su orden en la lista. */
public record CombatantRequest(
        Long characterId,
        @NotBlank(message = "{validation.encounter.name.required}")
        @Size(max = 120, message = "{validation.encounter.name.size}")
        String name,
        @NotNull(message = "{validation.encounter.kind.required}")
        CombatantKind kind,
        @NotNull(message = "{validation.encounter.hp.required}")
        @Min(value = -100_000, message = "{validation.encounter.hp.range}")
        @Max(value = 100_000, message = "{validation.encounter.hp.range}")
        Integer hp,
        @Min(value = 0, message = "{validation.encounter.hp.range}")
        @Max(value = 100_000, message = "{validation.encounter.hp.range}")
        Integer hpMax,
        @NotNull(message = "{validation.encounter.initiative.range}")
        @Min(value = -100, message = "{validation.encounter.initiative.range}")
        @Max(value = 100, message = "{validation.encounter.initiative.range}")
        Integer initiativeMod,
        @Min(value = -200, message = "{validation.encounter.initiative.range}")
        @Max(value = 200, message = "{validation.encounter.initiative.range}")
        Integer initiativeRoll,
        boolean currentTurn,
        boolean defeated
) {}
