// ...new file...
package ar.utn.tup.goblinmaster.users.dto;

import jakarta.validation.constraints.NotBlank;

public record UpdateUserRequest(
        @NotBlank(message = "username no puede estar vacío")
        String username
) {}

