package ar.utn.tup.goblinmaster.users.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record UpdateUserRequest(
        @NotBlank(message = "{validation.username.blank}")
        @Size(min = 3, max = 50, message = "{validation.username.size}")
        String username
) {}
