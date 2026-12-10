package ar.utn.tup.goblinmaster.dice.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Size;

import java.util.List;

/** Un objetivo de la tirada grupal: un personaje de la campaña o un nombre libre, con sus modificadores. */
public record GroupTargetRequest(
        Long characterId,
        @Size(max = 100, message = "{validation.dice.targetName.size}") String name,
        @Valid @Size(max = 10, message = "{validation.dice.modifiers.size}") List<ModifierRequest> modifiers
) {}
