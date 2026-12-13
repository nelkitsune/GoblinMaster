package ar.utn.tup.goblinmaster.campaigns;

import ar.utn.tup.goblinmaster.common.images.ImageCategory;
import ar.utn.tup.goblinmaster.common.images.ImageStorageService;
import ar.utn.tup.goblinmaster.users.UserService;
import org.springframework.http.MediaType;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.Map;

/** Portada de la campaña: solo el dueño puede cambiarla. */
@RestController
@RequestMapping("/api/campaigns")
public class CampaignImageController {

    private final CampaignAccessService access;
    private final CampaignService campaignService;
    private final UserService userService;
    private final ImageStorageService images;

    public CampaignImageController(CampaignAccessService access, CampaignService campaignService,
                                   UserService userService, ImageStorageService images) {
        this.access = access;
        this.campaignService = campaignService;
        this.userService = userService;
        this.images = images;
    }

    @PostMapping(value = "/{id}/image", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public Map<String, String> uploadCampaignImage(@PathVariable Long id,
                                                   @RequestPart("file") MultipartFile file,
                                                   Authentication auth) {
        // Antes de subir nada: sin permiso no se toca el servicio. Se vuelve a verificar al asignarla.
        access.ensureOwnerOfActive(id, auth);
        Long ownerId = userService.requireActive(auth).getId();
        String url = images.replace(file, ImageCategory.CAMPAIGN, ownerId,
                image -> campaignService.setImage(id, image, auth));
        return Map.of("imageUrl", url);
    }
}
