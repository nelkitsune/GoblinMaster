package ar.utn.tup.goblinmaster.magic.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Alta de una clase lanzadora. Si falta el nombre en inglés se usa el español. */
public record SpellClassRequest(
        @NotBlank(message = "{validation.code.required}") @Size(max = 64) String code,
        @NotBlank(message = "{validation.name.required}") @Size(max = 128) String nameEs,
        @Size(max = 128) String nameEn
) {}
