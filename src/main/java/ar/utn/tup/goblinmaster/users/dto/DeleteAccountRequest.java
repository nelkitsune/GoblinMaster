package ar.utn.tup.goblinmaster.users.dto;

import jakarta.validation.constraints.NotBlank;

/** Confirmación de la baja: la contraseña actual. */
public record DeleteAccountRequest(
        @NotBlank(message = "{validation.password.required}") String password
) {}
