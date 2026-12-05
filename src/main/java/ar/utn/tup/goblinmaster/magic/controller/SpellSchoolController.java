package ar.utn.tup.goblinmaster.magic.controller;

import ar.utn.tup.goblinmaster.common.exception.NotFoundException;
import ar.utn.tup.goblinmaster.magic.dto.SpellSchoolDTO;
import ar.utn.tup.goblinmaster.magic.dto.SpellSubschoolDTO;
import ar.utn.tup.goblinmaster.magic.entity.SpellSchool;
import ar.utn.tup.goblinmaster.magic.entity.SpellSubschool;
import ar.utn.tup.goblinmaster.magic.repository.SpellSchoolRepository;
import ar.utn.tup.goblinmaster.magic.repository.SpellSubschoolRepository;
import org.springframework.data.domain.Sort;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/** Escuelas de magia y sus subescuelas (datos de referencia, lectura pública). */
@RestController
@RequestMapping("/api/magic/spell-schools")
public class SpellSchoolController {

    private final SpellSchoolRepository repo;
    private final SpellSubschoolRepository subsRepo;

    public SpellSchoolController(SpellSchoolRepository repo, SpellSubschoolRepository subsRepo) {
        this.repo = repo;
        this.subsRepo = subsRepo;
    }

    @GetMapping
    public List<SpellSchoolDTO> getAll() {
        Map<Long, List<SpellSubschoolDTO>> subsBySchool = subsRepo.findAllWithSchool().stream()
                .collect(Collectors.groupingBy(ss -> ss.getSchool().getId(),
                        Collectors.mapping(SpellSchoolController::toDto, Collectors.toList())));
        return repo.findAll(Sort.by("name")).stream()
                .map(s -> new SpellSchoolDTO(s.getId(), s.getCode(), s.getName(),
                        subsBySchool.getOrDefault(s.getId(), List.of())))
                .toList();
    }

    @GetMapping("/{id}")
    public SpellSchoolDTO getById(@PathVariable Long id) {
        SpellSchool s = repo.findById(id).orElseThrow(() -> new NotFoundException("Escuela no encontrada"));
        return new SpellSchoolDTO(s.getId(), s.getCode(), s.getName(), subschoolsOf(id));
    }

    @GetMapping("/{id}/subschools")
    public List<SpellSubschoolDTO> getSubschools(@PathVariable Long id) {
        if (!repo.existsById(id)) throw new NotFoundException("Escuela no encontrada");
        return subschoolsOf(id);
    }

    private List<SpellSubschoolDTO> subschoolsOf(Long schoolId) {
        return subsRepo.findBySchoolId(schoolId).stream().map(SpellSchoolController::toDto).toList();
    }

    private static SpellSubschoolDTO toDto(SpellSubschool ss) {
        return new SpellSubschoolDTO(ss.getId(), ss.getName());
    }
}
