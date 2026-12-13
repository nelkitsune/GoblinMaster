package ar.utn.tup.goblinmaster.characters;

import ar.utn.tup.goblinmaster.characters.dto.CharacterCreateRequest;
import ar.utn.tup.goblinmaster.common.images.ImageCategory;
import ar.utn.tup.goblinmaster.common.images.ImageStorageService;
import ar.utn.tup.goblinmaster.users.UserService;
import org.springframework.http.MediaType;
import org.springframework.web.multipart.MultipartFile;
import java.util.Map;
import ar.utn.tup.goblinmaster.characters.dto.CharacterResponse;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/characters")
public class CharacterController {

    private final CharacterService service;
    private final UserService userService;
    private final ImageStorageService images;

    public CharacterController(CharacterService service, UserService userService, ImageStorageService images) {
        this.service = service;
        this.userService = userService;
        this.images = images;
    }

    /** Imagen del personaje: la puede cambiar quien puede editarlo. */
    @PostMapping(value = "/{id}/image", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public Map<String, String> uploadImage(@PathVariable Long id, @RequestPart("file") MultipartFile file, Authentication auth) {
        // Antes de subir nada: sin permiso no se toca el servicio. Se vuelve a verificar al asignarla.
        service.ensureManageable(id, auth);
        Long ownerId = userService.requireActive(auth).getId();
        String url = images.replace(file, ImageCategory.CHARACTER, ownerId,
                image -> service.setImage(id, image, auth));
        return Map.of("imageUrl", url);
    }

    @PostMapping
    public ResponseEntity<CharacterResponse> create(@Valid @RequestBody CharacterCreateRequest req, Authentication auth) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.create(req, auth));
    }

    /** Personajes creados por el usuario o asignados a él. */
    @GetMapping
    public List<CharacterResponse> list(Authentication auth) {
        return service.list(auth);
    }

    @GetMapping("/{id}")
    public CharacterResponse get(@PathVariable Long id, Authentication auth) {
        return service.get(id, auth);
    }

    @PatchMapping("/{id}")
    public CharacterResponse update(@PathVariable Long id, @Valid @RequestBody CharacterCreateRequest req,
                                    Authentication auth) {
        return service.update(id, req, auth);
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable Long id, Authentication auth) {
        service.delete(id, auth);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/{id}/campaigns/{campaignId}")
    public ResponseEntity<Void> addToCampaign(@PathVariable Long id, @PathVariable Long campaignId,
                                              Authentication auth) {
        service.addToCampaign(id, campaignId, auth);
        return ResponseEntity.noContent().build();
    }
}
