package ar.utn.tup.goblinmaster.rules.dto;

import jakarta.validation.constraints.Size;

/**
 * Textos de una regla en un idioma. Se usa al crear o editar (dentro de
 * {@link RuleCreateRequest#translations()}) y al leer las traducciones para un formulario.
 */
public record RuleTextDto(
        @Size(max = 200, message = "{validation.name.size}") String name,
        @Size(max = 50000, message = "{validation.field.size}") String description,
        @Size(max = 200, message = "{validation.field.size}") String books,
        @Size(max = 100, message = "{validation.field.size}") String pages
) {}
