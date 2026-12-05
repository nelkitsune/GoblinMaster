package ar.utn.tup.goblinmaster.magic.controller;

import ar.utn.tup.goblinmaster.common.exception.NotFoundException;
import ar.utn.tup.goblinmaster.common.i18n.AppLocale;
import ar.utn.tup.goblinmaster.common.i18n.LocalizedSort;
import ar.utn.tup.goblinmaster.common.i18n.Messages;
import ar.utn.tup.goblinmaster.magic.dto.SpellSchoolDTO;
import ar.utn.tup.goblinmaster.magic.dto.SpellSubschoolDTO;
import ar.utn.tup.goblinmaster.magic.entity.SpellSchool;
import ar.utn.tup.goblinmaster.magic.entity.SpellSubschool;
import ar.utn.tup.goblinmaster.magic.repository.SpellSchoolRepository;
import ar.utn.tup.goblinmaster.magic.repository.SpellSubschoolRepository;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/** Escuelas de magia y sus subescuelas (datos de referencia, lectura pública). */
@RestController
@RequestMapping("/api/magic/spell-schools")
@Transactional(readOnly = true)
public class SpellSchoolController {

    private final SpellSchoolRepository repo;
    private final SpellSubschoolRepository subsRepo;

    public SpellSchoolController(SpellSchoolRepository repo, SpellSubschoolRepository subsRepo) {
        this.repo = repo;
        this.subsRepo = subsRepo;
    }

    @GetMapping
    public List<SpellSchoolDTO> getAll() {
        String lang = AppLocale.current();
        Map<Long, List<SpellSubschool>> subsBySchool = subsRepo.findAllWithSchool().stream()
                .collect(Collectors.groupingBy(ss -> ss.getSchool().getId()));
        return repo.findAll().stream()
                .sorted(LocalizedSort.byName(lang, (SpellSchool s) -> s.name(lang)))
                .map(s -> toDto(s, subsBySchool.getOrDefault(s.getId(), List.of()), lang))
                .toList();
    }

    @GetMapping("/{id}")
    public SpellSchoolDTO getById(@PathVariable Long id) {
        SpellSchool s = repo.findById(id).orElseThrow(SpellSchoolController::notFound);
        return toDto(s, subsRepo.findBySchoolId(id), AppLocale.current());
    }

    @GetMapping("/{id}/subschools")
    public List<SpellSubschoolDTO> getSubschools(@PathVariable Long id) {
        if (!repo.existsById(id)) throw notFound();
        String lang = AppLocale.current();
        return subschoolDtos(subsRepo.findBySchoolId(id), lang);
    }

    private static SpellSchoolDTO toDto(SpellSchool s, List<SpellSubschool> subs, String lang) {
        return new SpellSchoolDTO(s.getId(), s.getCode(), s.name(lang), subschoolDtos(subs, lang));
    }

    private static List<SpellSubschoolDTO> subschoolDtos(List<SpellSubschool> subs, String lang) {
        return subs.stream()
                .sorted(LocalizedSort.byName(lang, (SpellSubschool ss) -> ss.name(lang)))
                .map(ss -> new SpellSubschoolDTO(ss.getId(), ss.getCode(), ss.name(lang)))
                .toList();
    }


    private static NotFoundException notFound() {
        return new NotFoundException(Messages.t("error.spellSchool.notFound"));
    }
}
