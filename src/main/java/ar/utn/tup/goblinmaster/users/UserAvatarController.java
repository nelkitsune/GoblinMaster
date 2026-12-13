package ar.utn.tup.goblinmaster.users;

import ar.utn.tup.goblinmaster.common.images.ImageCategory;
import ar.utn.tup.goblinmaster.common.images.ImageStorageService;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.Map;

@RestController
@RequestMapping("/api/users")
public class UserAvatarController {

    private final UserService userService;
    private final ImageStorageService images;

    public UserAvatarController(UserService userService, ImageStorageService images) {
        this.userService = userService;
        this.images = images;
    }

    @PostMapping(value = "/me/avatar", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public Map<String, String> uploadAvatar(@RequestPart("file") MultipartFile file) {
        User current = userService.getCurrentUser();
        String url = images.replace(file, ImageCategory.AVATAR, current.getId(),
                image -> userService.setAvatar(current.getId(), image));
        return Map.of("avatarUrl", url);
    }
}
