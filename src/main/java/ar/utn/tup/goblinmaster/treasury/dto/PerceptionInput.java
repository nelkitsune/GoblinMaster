package ar.utn.tup.goblinmaster.treasury.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

/** La tirada de un robo: la CD del ladrón y el resultado de Percepción que sacó el jugador. */
public record PerceptionInput(
        @NotNull(message = "{validation.treasury.perception.required}")
        @Min(value = 0, message = "{validation.treasury.perception.range}")
        @Max(value = 999, message = "{validation.treasury.perception.range}") Integer dc,
        @NotNull(message = "{validation.treasury.perception.required}")
        @Min(value = 0, message = "{validation.treasury.perception.range}")
        @Max(value = 999, message = "{validation.treasury.perception.range}") Integer result
) {
    public boolean noticed() {
        return result >= dc;
    }
}
