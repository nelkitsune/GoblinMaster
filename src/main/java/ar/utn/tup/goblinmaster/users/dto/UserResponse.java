package ar.utn.tup.goblinmaster.users.dto;

/**
 * Perfil de usuario. Los nombres en snake_case (avatar_url, user_code) se mantienen
 * por compatibilidad con el frontend.
 */
public record UserResponse(
        Long id,
        String username,
        String email,
        String avatar_url,
        String user_code,
        String role,
        String biography,
        boolean active,
        String locale
) {}
