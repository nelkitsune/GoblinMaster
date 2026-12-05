package ar.utn.tup.goblinmaster.auth.dto;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record RegisterRequest(
        @NotBlank(message = "{validation.username.required}")
        @Size(min = 3, max = 50, message = "{validation.username.size}")
        String username,
        @NotBlank(message = "{validation.email.required}") @Email(message = "{validation.email.invalid}") @Size(max = 100)
        String email,
        @NotBlank(message = "{validation.password.new.required}")
        @Size(min = 8, max = 100, message = "{validation.password.size}")
        @Pattern(
                regexp = "^(?=.*[a-z])(?=.*[A-Z])(?=.*\\d).+$",
                message = "{validation.password.pattern}"
        ) String password,
        /** Aceptación de los Términos y la Política de privacidad. Si falta, vale false y se rechaza. */
        @AssertTrue(message = "{validation.terms.required}")
        boolean acceptTerms
) {}
