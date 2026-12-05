package ar.utn.tup.goblinmaster.characters.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * Alta y edición de personajes.
 * userId: jugador al que se asigna el personaje (null para PNJ).
 */
public record CharacterCreateRequest(
        Long userId,
        @NotBlank(message = "Ingresá un nombre") @Size(max = 120, message = "El nombre admite hasta 120 caracteres")
        String name,
        @NotNull(message = "Indicá los puntos de golpe")
        @Min(value = 0, message = "Los puntos de golpe no pueden ser negativos")
        @Max(value = 100000, message = "Valor de puntos de golpe demasiado alto")
        Integer maxHp,
        @NotNull(message = "Indicá la iniciativa base")
        @Min(value = -100, message = "Iniciativa fuera de rango") @Max(value = 100, message = "Iniciativa fuera de rango")
        Integer baseInitiative,
        Boolean isNpc
) {}
