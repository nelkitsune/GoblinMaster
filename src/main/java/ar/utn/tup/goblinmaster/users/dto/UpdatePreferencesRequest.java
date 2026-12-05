package ar.utn.tup.goblinmaster.users.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

/** Preferencias editables del usuario. */
public record UpdatePreferencesRequest(
        @NotBlank(message = "{validation.locale.invalid}")
        @Pattern(regexp = "es|en", message = "{validation.locale.invalid}")
        String locale
) {}
