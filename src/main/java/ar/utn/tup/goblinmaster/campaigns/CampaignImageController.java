package ar.utn.tup.goblinmaster.campaigns;

import ar.utn.tup.goblinmaster.common.cloudinary.CloudinaryService;
import ar.utn.tup.goblinmaster.common.cloudinary.ImageUploadResult;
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
    private final CloudinaryService cloudinaryService;

    public CampaignImageController(CampaignAccessService access, CampaignService campaignService,
                                   CloudinaryService cloudinaryService) {
        this.access = access;
        this.campaignService = campaignService;
        this.cloudinaryService = cloudinaryService;
    }

    @PostMapping(value = "/{id}/image", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public Map<String, String> uploadCampaignImage(@PathVariable Long id,
                                                   @RequestPart("file") MultipartFile file,
                                                   Authentication auth) {
        access.ensureOwnerOfActive(id, auth);
        String previousPublicId = access.requireCampaign(id).getImagePublicId();

        ImageUploadResult res = cloudinaryService.uploadImage(file, "goblinmaster/campaigns/" + id);
        campaignService.updateImage(id, res.secureUrl(), res.publicId());
        cloudinaryService.deleteImageQuietly(previousPublicId);

        return Map.of("imageUrl", res.secureUrl());
    }
}
