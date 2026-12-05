package ar.utn.tup.goblinmaster.auth.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record RegisterRequest(
        @NotBlank(message = "Ingresá un nombre de usuario")
        @Size(min = 3, max = 50, message = "El nombre de usuario debe tener entre 3 y 50 caracteres")
        String username,
        @NotBlank(message = "Ingresá tu email") @Email(message = "El email no es válido") @Size(max = 100)
        String email,
        @NotBlank(message = "Ingresá una contraseña")
        @Size(min = 8, max = 100, message = "La contraseña debe tener al menos 8 caracteres")
        @Pattern(
                regexp = "^(?=.*[a-z])(?=.*[A-Z])(?=.*\\d).+$",
                message = "La contraseña debe incluir mayúsculas, minúsculas y números"
        ) String password
) {}
