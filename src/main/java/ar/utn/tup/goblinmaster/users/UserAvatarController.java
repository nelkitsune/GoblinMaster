package ar.utn.tup.goblinmaster.users;

import ar.utn.tup.goblinmaster.common.cloudinary.CloudinaryService;
import ar.utn.tup.goblinmaster.common.cloudinary.ImageUploadResult;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.Map;

@RestController
@RequestMapping("/api/users")
public class UserAvatarController {

    private final UserService userService;
    private final CloudinaryService cloudinaryService;

    public UserAvatarController(UserService userService, CloudinaryService cloudinaryService) {
        this.userService = userService;
        this.cloudinaryService = cloudinaryService;
    }

    @PostMapping(value = "/me/avatar", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public Map<String, String> uploadAvatar(@RequestPart("file") MultipartFile file) {
        User current = userService.getCurrentUser();
        String previousPublicId = current.getAvatarPublicId();

        ImageUploadResult res = cloudinaryService.uploadImage(file, "goblinmaster/avatars/users/" + current.getId());
        userService.updateAvatar(current, res.secureUrl(), res.publicId());
        cloudinaryService.deleteImageQuietly(previousPublicId);

        return Map.of("avatarUrl", res.secureUrl());
    }
}
