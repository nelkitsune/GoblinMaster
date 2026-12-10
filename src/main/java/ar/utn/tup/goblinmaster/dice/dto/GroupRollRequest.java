package ar.utn.tup.goblinmaster.dice.dto;

import ar.utn.tup.goblinmaster.dice.RollVisibility;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;

import java.util.List;

/**
 * Tirada grupal (solo el director). Cada objetivo tira: fórmula base + atributo numérico
 * {@code attributeName} de su ficha (si lo tiene) + {@code modifiers} (para todos) + los suyos.
 */
public record GroupRollRequest(
        @NotBlank(message = "{validation.dice.formula.required}") @Size(max = 100, message = "{validation.dice.formula.size}") String formula,
        @Size(max = 120, message = "{validation.dice.label.size}") String label,
        @Size(max = 60, message = "{validation.dice.attribute.size}") String attributeName,
        RollVisibility visibility,
        boolean inCombat,
        @Valid @Size(max = 10, message = "{validation.dice.modifiers.size}") List<ModifierRequest> modifiers,
        @Valid @NotEmpty(message = "{validation.dice.targets.required}") @Size(max = 30, message = "{validation.dice.targets.size}")
        List<GroupTargetRequest> targets
) {}
