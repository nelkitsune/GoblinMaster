package ar.utn.tup.goblinmaster.treasury.dto;

import jakarta.validation.constraints.Size;

/** Corrección de un movimiento: el motivo es opcional. */
public record CorrectionRequest(
        @Size(max = 255, message = "{validation.treasury.reason.size}") String description
) {}
