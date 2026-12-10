package ar.utn.tup.goblinmaster.dice.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;

/** Sumando con nombre: "+4 mascota atenta", "-5 distraído". */
public record ModifierRequest(
        @Size(max = 40, message = "{validation.dice.modifierLabel.size}") String label,
        @Min(value = -10_000, message = "{validation.dice.modifierValue.range}")
        @Max(value = 10_000, message = "{validation.dice.modifierValue.range}") int value
) {}
