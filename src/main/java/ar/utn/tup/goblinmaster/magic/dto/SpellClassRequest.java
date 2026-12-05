package ar.utn.tup.goblinmaster.magic.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record SpellClassRequest(
        @NotBlank @Size(max = 64) String code,
        @NotBlank @Size(max = 128) String name
) {}
