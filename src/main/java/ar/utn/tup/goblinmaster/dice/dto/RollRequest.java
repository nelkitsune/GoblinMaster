package ar.utn.tup.goblinmaster.dice.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.util.List;

/** Tirada general (sin campaña). La fórmula la valida el parser. */
public record RollRequest(
        @NotBlank(message = "{validation.dice.formula.required}") @Size(max = 100, message = "{validation.dice.formula.size}") String formula,
        @Valid @Size(max = 10, message = "{validation.dice.modifiers.size}") List<ModifierRequest> modifiers,
        @Size(max = 120, message = "{validation.dice.label.size}") String label
) {}
