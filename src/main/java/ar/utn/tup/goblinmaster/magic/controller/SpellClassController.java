package ar.utn.tup.goblinmaster.magic.controller;

import ar.utn.tup.goblinmaster.common.exception.ConflictException;
import ar.utn.tup.goblinmaster.common.i18n.AppLocale;
import ar.utn.tup.goblinmaster.common.i18n.LocalizedSort;
import ar.utn.tup.goblinmaster.common.i18n.Messages;
import ar.utn.tup.goblinmaster.magic.dto.SpellClassRequest;
import ar.utn.tup.goblinmaster.magic.dto.SpellClassResponse;
import ar.utn.tup.goblinmaster.magic.entity.SpellClass;
import ar.utn.tup.goblinmaster.magic.repository.SpellClassRepository;
import jakarta.validation.Valid;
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
    @Transactional(readOnly = true)
    public List<SpellClassResponse> getAll() {
        String lang = AppLocale.current();
        return repo.findAll().stream()
                .sorted(LocalizedSort.byName(lang, (SpellClass c) -> c.name(lang)))
                .map(c -> new SpellClassResponse(c.getId(), c.getCode(), c.name(lang)))
                .toList();
    }

    @PostMapping
    @PreAuthorize("hasRole('ADMIN')")
    @Transactional
    public ResponseEntity<SpellClassResponse> create(@Valid @RequestBody SpellClassRequest req) {
        String code = req.code().trim();
        if (repo.findByCode(code).isPresent()) {
            throw new ConflictException(Messages.t("error.spellClass.duplicate"));
        }
        SpellClass sc = new SpellClass();
        sc.setCode(code);
        sc.setNameEs(req.nameEs().trim());
        sc.setNameEn(req.nameEn() == null || req.nameEn().isBlank() ? sc.getNameEs() : req.nameEn().trim());
        SpellClass saved = repo.save(sc);
        String lang = AppLocale.current();
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(new SpellClassResponse(saved.getId(), saved.getCode(), saved.name(lang)));
    }
}
