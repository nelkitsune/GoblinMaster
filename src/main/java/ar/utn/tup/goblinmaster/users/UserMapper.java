package ar.utn.tup.goblinmaster.users;

import ar.utn.tup.goblinmaster.users.dto.UserDto;
import ar.utn.tup.goblinmaster.users.dto.UserResponse;

/** Conversión de la entidad User a sus DTO. Nunca expone la contraseña. */
public final class UserMapper {

    private UserMapper() {}

    public static UserDto toDto(User u) {
        return new UserDto(u.getId(), u.getUsername(), u.getEmail(), u.getRole().name(),
                u.getUserCode(), u.getAvatarUrl(), u.getLocale());
    }

    public static UserResponse toResponse(User u) {
        return new UserResponse(u.getId(), u.getUsername(), u.getEmail(), u.getAvatarUrl(),
                u.getUserCode(), u.getRole().name(), u.getBiography(), u.isActive(), u.getLocale());
    }
}
