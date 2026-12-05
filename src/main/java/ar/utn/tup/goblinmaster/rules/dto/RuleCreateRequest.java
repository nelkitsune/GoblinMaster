package ar.utn.tup.goblinmaster.rules.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;

import java.util.Map;

/** Alta o edición de una regla: los textos por idioma ("es", "en"); alcanza con uno. */
public record RuleCreateRequest(
        @NotEmpty(message = "{validation.translations.required}")
        Map<String, @Valid RuleTextDto> translations
) {}
