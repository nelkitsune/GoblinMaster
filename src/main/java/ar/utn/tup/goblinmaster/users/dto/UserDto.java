package ar.utn.tup.goblinmaster.users.dto;

/** Usuario devuelto al iniciar sesión, registrarse o consultar /auth/me. */
public record UserDto(
        Long id,
        String username,
        String email,
        String role,
        String userCode,
        String avatarUrl
) {}
