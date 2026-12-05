package ar.utn.tup.goblinmaster.auth.dto;

import ar.utn.tup.goblinmaster.users.dto.UserDto;

/**
 * Respuesta de login y registro. El token no viaja en el cuerpo: va en la cookie HttpOnly
 * {@code gm_session}, que el JavaScript de la página no puede leer.
 */
public record AuthResponse(UserDto user) {}
