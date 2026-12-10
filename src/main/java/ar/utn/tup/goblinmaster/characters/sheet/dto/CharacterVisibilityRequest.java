package ar.utn.tup.goblinmaster.characters.sheet.dto;

import jakarta.validation.constraints.NotNull;

public record CharacterVisibilityRequest(
        @NotNull(message = "{validation.character.visibility.required}") Boolean visibleToPlayers
) {}
