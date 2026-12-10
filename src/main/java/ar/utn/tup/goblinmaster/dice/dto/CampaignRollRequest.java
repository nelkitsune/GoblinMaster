package ar.utn.tup.goblinmaster.dice.dto;

import ar.utn.tup.goblinmaster.dice.RollVisibility;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.util.List;

/**
 * Tirada de campaña. {@code visibility}: PUBLIC (por defecto) o SECRET (solo el director).
 * {@code inCombat}: guarda la ronda del combate actual de la campaña, si hay uno.
 */
public record CampaignRollRequest(
        @NotBlank(message = "{validation.dice.formula.required}") @Size(max = 100, message = "{validation.dice.formula.size}") String formula,
        @Valid @Size(max = 10, message = "{validation.dice.modifiers.size}") List<ModifierRequest> modifiers,
        @Size(max = 120, message = "{validation.dice.label.size}") String label,
        Long characterId,
        RollVisibility visibility,
        boolean inCombat
) {}
