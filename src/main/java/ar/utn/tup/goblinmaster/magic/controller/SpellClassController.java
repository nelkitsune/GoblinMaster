package ar.utn.tup.goblinmaster.magic.controller;

import ar.utn.tup.goblinmaster.common.exception.ConflictException;
import ar.utn.tup.goblinmaster.magic.dto.SpellClassRequest;
import ar.utn.tup.goblinmaster.magic.dto.SpellClassResponse;
import ar.utn.tup.goblinmaster.magic.entity.SpellClass;
import ar.utn.tup.goblinmaster.magic.repository.SpellClassRepository;
import jakarta.validation.Valid;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/** Clases lanzadoras de conjuros (datos de referencia). */
@RestController
@RequestMapping("/api/magic/spell-classes")
public class SpellClassController {

    private final SpellClassRepository repo;

    public SpellClassController(SpellClassRepository repo) {
        this.repo = repo;
    }

    @GetMapping
    public List<SpellClassResponse> getAll() {
        return repo.findAll(Sort.by("name")).stream()
                .map(c -> new SpellClassResponse(c.getId(), c.getCode(), c.getName()))
                .toList();
    }

    @PostMapping
    @PreAuthorize("hasRole('ADMIN')")
    @Transactional
    public ResponseEntity<SpellClassResponse> create(@Valid @RequestBody SpellClassRequest req) {
        String code = req.code().trim();
        if (repo.findByCode(code).isPresent()) {
            throw new ConflictException("Ya existe una clase con ese código");
        }
        SpellClass sc = new SpellClass();
        sc.setCode(code);
        sc.setName(req.name().trim());
        SpellClass saved = repo.save(sc);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(new SpellClassResponse(saved.getId(), saved.getCode(), saved.getName()));
    }
}
