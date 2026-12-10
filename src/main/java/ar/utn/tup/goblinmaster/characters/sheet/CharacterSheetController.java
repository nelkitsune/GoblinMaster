package ar.utn.tup.goblinmaster.characters.sheet;

import ar.utn.tup.goblinmaster.characters.sheet.dto.*;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/** Ficha, visibilidad, atributos y notas de un personaje dentro de una campaña. */
@RestController
@RequestMapping("/api/campaigns/{campaignId}/characters/{characterId}")
public class CharacterSheetController {

    private final CharacterSheetService service;

    public CharacterSheetController(CharacterSheetService service) {
        this.service = service;
    }

    @GetMapping
    public CharacterSheetResponse sheet(@PathVariable Long campaignId, @PathVariable Long characterId, Authentication auth) {
        return service.sheet(campaignId, characterId, auth);
    }

    /** Solo el director: muestra u oculta el PNJ a los jugadores. */
    @PatchMapping("/visibility")
    public ResponseEntity<Void> visibility(@PathVariable Long campaignId, @PathVariable Long characterId,
                                           @Valid @RequestBody CharacterVisibilityRequest req, Authentication auth) {
        service.setVisibility(campaignId, characterId, req.visibleToPlayers(), auth);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/attributes")
    public ResponseEntity<AttributeResponse> addAttribute(@PathVariable Long campaignId, @PathVariable Long characterId,
                                                          @Valid @RequestBody AttributeRequest req, Authentication auth) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.addAttribute(campaignId, characterId, req, auth));
    }

    @PatchMapping("/attributes/{attributeId}")
    public AttributeResponse updateAttribute(@PathVariable Long campaignId, @PathVariable Long characterId,
                                             @PathVariable Long attributeId, @Valid @RequestBody AttributeRequest req,
                                             Authentication auth) {
        return service.updateAttribute(campaignId, characterId, attributeId, req, auth);
    }

    @DeleteMapping("/attributes/{attributeId}")
    public ResponseEntity<Void> deleteAttribute(@PathVariable Long campaignId, @PathVariable Long characterId,
                                                @PathVariable Long attributeId, Authentication auth) {
        service.deleteAttribute(campaignId, characterId, attributeId, auth);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/notes")
    public List<NoteResponse> notes(@PathVariable Long campaignId, @PathVariable Long characterId, Authentication auth) {
        return service.listNotes(campaignId, characterId, auth);
    }

    @PostMapping("/notes")
    public ResponseEntity<NoteResponse> addNote(@PathVariable Long campaignId, @PathVariable Long characterId,
                                                @Valid @RequestBody NoteRequest req, Authentication auth) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.addNote(campaignId, characterId, req, auth));
    }

    @PatchMapping("/notes/{noteId}")
    public NoteResponse updateNote(@PathVariable Long campaignId, @PathVariable Long characterId, @PathVariable Long noteId,
                                   @Valid @RequestBody NoteRequest req, Authentication auth) {
        return service.updateNote(campaignId, characterId, noteId, req, auth);
    }

    @DeleteMapping("/notes/{noteId}")
    public ResponseEntity<Void> deleteNote(@PathVariable Long campaignId, @PathVariable Long characterId,
                                           @PathVariable Long noteId, Authentication auth) {
        service.deleteNote(campaignId, characterId, noteId, auth);
        return ResponseEntity.noContent().build();
    }
}
