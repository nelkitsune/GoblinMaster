package ar.utn.tup.goblinmaster.rules;

import ar.utn.tup.goblinmaster.rules.dto.RuleCreateRequest;
import ar.utn.tup.goblinmaster.rules.dto.RuleResponse;
import ar.utn.tup.goblinmaster.rules.dto.RuleTextDto;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/rules")
public class RuleController {

    private final RuleService service;

    public RuleController(RuleService service) {
        this.service = service;
    }

    /** Reglas oficiales (públicas). */
    @GetMapping
    public List<RuleResponse> listOfficial() {
        return service.listOfficialRules();
    }

    /** Reglas caseras del usuario. */
    @GetMapping("/mine")
    public List<RuleResponse> mine(Authentication auth) {
        return service.listMyRules(auth);
    }

    @GetMapping("/{id}")
    public RuleResponse get(@PathVariable Long id, Authentication auth) {
        return service.getRule(id, auth);
    }

    /** Textos guardados por idioma, para editar la regla (autor, o ADMIN si es oficial). */
    @GetMapping("/{id}/translations")
    public Map<String, RuleTextDto> translations(@PathVariable Long id, Authentication auth) {
        return service.translations(id, auth);
    }

    /** Crea una regla casera del usuario. */
    @PostMapping
    public ResponseEntity<RuleResponse> create(@Valid @RequestBody RuleCreateRequest req, Authentication auth) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.createCustomRule(req, auth));
    }

    @PostMapping("/official")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<RuleResponse> createOfficial(@Valid @RequestBody RuleCreateRequest req, Authentication auth) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.createOfficialRule(req, auth));
    }

    @PatchMapping("/{id}")
    public RuleResponse update(@PathVariable Long id, @Valid @RequestBody RuleCreateRequest req, Authentication auth) {
        return service.updateRule(id, req, auth);
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable Long id, Authentication auth) {
        service.deleteRule(id, auth);
        return ResponseEntity.noContent().build();
    }
}
