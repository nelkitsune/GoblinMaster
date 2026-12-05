package ar.utn.tup.goblinmaster.rules.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record RuleCreateRequest(
        @NotBlank(message = "Ingresá un nombre") @Size(max = 200, message = "El nombre admite hasta 200 caracteres")
        String name,
        @Size(max = 200, message = "El nombre original admite hasta 200 caracteres") String originalName,
        @NotBlank(message = "Ingresá la descripción") String description,
        @Size(max = 100, message = "Las páginas admiten hasta 100 caracteres") String pages,
        @Size(max = 200, message = "Los libros admiten hasta 200 caracteres") String books
) {}
