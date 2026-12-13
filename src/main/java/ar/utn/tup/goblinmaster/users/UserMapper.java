package ar.utn.tup.goblinmaster.users;

import ar.utn.tup.goblinmaster.common.images.ImageUrls;
import ar.utn.tup.goblinmaster.users.dto.UserDto;
import ar.utn.tup.goblinmaster.users.dto.UserResponse;
import org.springframework.stereotype.Component;

/** Conversión de la entidad User a sus DTO. Nunca expone la contraseña. */
@Component
public class UserMapper {

    private final ImageUrls imageUrls;

    public UserMapper(ImageUrls imageUrls) {
        this.imageUrls = imageUrls;
    }

    public UserDto toDto(User u) {
        return new UserDto(u.getId(), u.getUsername(), u.getEmail(), u.getRole().name(),
                u.getUserCode(), avatarUrl(u), u.getLocale());
    }

    public UserResponse toResponse(User u) {
        return new UserResponse(u.getId(), u.getUsername(), u.getEmail(), avatarUrl(u),
                u.getUserCode(), u.getRole().name(), u.getBiography(), u.isActive(), u.getLocale());
    }

    private String avatarUrl(User u) {
        return imageUrls.url(u.getAvatarImage());
    }
}
