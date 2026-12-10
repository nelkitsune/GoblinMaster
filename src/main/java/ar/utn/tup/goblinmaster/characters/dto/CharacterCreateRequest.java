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
        @NotBlank(message = "{validation.name.required}") @Size(max = 120, message = "{validation.character.name.size}")
        String name,
        @NotNull(message = "{validation.character.hp.required}")
        @Min(value = 0, message = "{validation.character.hp.min}")
        @Max(value = 100000, message = "{validation.character.hp.max}")
        Integer maxHp,
        @NotNull(message = "{validation.character.initiative.required}")
        @Min(value = -100, message = "{validation.character.initiative.range}") @Max(value = 100, message = "{validation.character.initiative.range}")
        Integer baseInitiative,
        Boolean isNpc,
        // Ficha (V55). Todos opcionales: vacío equivale a sin dato.
        @Size(max = 5000, message = "{validation.character.description.size}") String description,
        @Size(max = 80, message = "{validation.character.race.size}") String race,
        @Size(max = 80, message = "{validation.character.class.size}") String characterClass,
        @Min(value = 0, message = "{validation.character.level.range}") @Max(value = 100, message = "{validation.character.level.range}")
        Integer level,
        @Size(max = 120, message = "{validation.character.affiliation.size}") String affiliation,
        @Size(max = 120, message = "{validation.character.location.size}") String location,
        @Size(max = 5000, message = "{validation.character.extraInfo.size}") String extraInfo
) {
    /** Solo los datos de combate, sin ficha. */
    public CharacterCreateRequest(Long userId, String name, Integer maxHp, Integer baseInitiative, Boolean isNpc) {
        this(userId, name, maxHp, baseInitiative, isNpc, null, null, null, null, null, null, null);
    }
}
