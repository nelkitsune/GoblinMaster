package ar.utn.tup.goblinmaster.magic.service;

import ar.utn.tup.goblinmaster.campaigns.Campaign;
import ar.utn.tup.goblinmaster.campaigns.CampaignAccessService;
import ar.utn.tup.goblinmaster.common.exception.ForbiddenException;
import ar.utn.tup.goblinmaster.common.exception.NotFoundException;
import ar.utn.tup.goblinmaster.magic.dto.SpellListItem;
import ar.utn.tup.goblinmaster.magic.dto.SpellRequest;
import ar.utn.tup.goblinmaster.magic.dto.SpellResponse;
import ar.utn.tup.goblinmaster.magic.entity.*;
import ar.utn.tup.goblinmaster.magic.mapper.SpellMapper;
import ar.utn.tup.goblinmaster.magic.repository.*;
import ar.utn.tup.goblinmaster.users.User;
import ar.utn.tup.goblinmaster.users.UserRepository;
import ar.utn.tup.goblinmaster.users.UserService;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Conjuros oficiales (owner null, los crea un ADMIN) y caseros (homebrew del usuario).
 * Un conjuro casero solo es visible para su autor, para ADMIN y para los miembros de las
 * campañas donde está habilitado.
 */
@Service
@Transactional
public class SpellServiceImpl implements SpellService {

    private final SpellRepository spellRepo;
    private final SpellSchoolRepository schoolRepo;
    private final SpellSubschoolRepository subschoolRepo;
    private final SpellClassRepository classRepo;
    private final SpellClassLevelRepository sclRepo;
    private final CampaignSpellRepository campaignSpellRepo;
    private final SpellMapper mapper;
    private final UserRepository userRepository;
    private final UserService userService;
    private final CampaignAccessService access;

    public SpellServiceImpl(SpellRepository spellRepo, SpellSchoolRepository schoolRepo,
                            SpellSubschoolRepository subschoolRepo, SpellClassRepository classRepo,
                            SpellClassLevelRepository sclRepo, CampaignSpellRepository campaignSpellRepo,
                            SpellMapper mapper, UserRepository userRepository, UserService userService,
                            CampaignAccessService access) {
        this.spellRepo = spellRepo;
        this.schoolRepo = schoolRepo;
        this.subschoolRepo = subschoolRepo;
        this.classRepo = classRepo;
        this.sclRepo = sclRepo;
        this.campaignSpellRepo = campaignSpellRepo;
        this.mapper = mapper;
        this.userRepository = userRepository;
        this.userService = userService;
        this.access = access;
    }

    /** Si quien crea es ADMIN el conjuro es oficial; si no, es casero del usuario. */
    @Override
    public SpellResponse create(SpellRequest req, Authentication auth) {
        User user = userService.requireActive(auth);
        Spell s = new Spell();
        applyFields(s, req);
        s.setOwner(UserService.isAdmin(user) ? null : user);
        s = spellRepo.save(s);
        replaceClassLevels(s, req.getClassLevels());
        return mapper.toResponse(s, sclRepo.findBySpellId(s.getId()));
    }

    @Override
    @Transactional(readOnly = true)
    public SpellResponse get(Long id, Authentication auth) {
        Spell s = spellRepo.findById(id).orElseThrow(() -> new NotFoundException("Conjuro no encontrado"));
        if (s.getOwner() != null && !canView(s, auth)) {
            throw new NotFoundException("Conjuro no encontrado");
        }
        return mapper.toResponse(s, sclRepo.findBySpellId(id));
    }

    /**
     * official=true: solo oficiales. Sin ese filtro, un usuario autenticado ve además
     * sus conjuros caseros; un visitante ve solo los oficiales.
     */
    @Override
    @Transactional(readOnly = true)
    public List<SpellListItem> search(String q, Boolean official, Authentication auth) {
        String query = q == null ? "" : q.trim();
        boolean authenticated = auth != null && !(auth instanceof AnonymousAuthenticationToken);
        List<Spell> spells = Boolean.TRUE.equals(official) || !authenticated
                ? spellRepo.searchOfficial(query)
                : spellRepo.searchOfficialAndOwn(query, auth.getName());
        return toListItems(spells);
    }

    @Override
    @Transactional(readOnly = true)
    public List<SpellListItem> getBySpellClass(Long spellClassId) {
        return toListItems(spellRepo.findOfficialBySpellClassId(spellClassId));
    }

    @Override
    @Transactional(readOnly = true)
    public List<SpellListItem> getBySpellClassAndLevel(Long spellClassId, Integer level) {
        return toListItems(spellRepo.findOfficialBySpellClassIdAndLevel(spellClassId, level));
    }

    @Override
    public SpellResponse update(Long id, SpellRequest req, Authentication auth) {
        Spell s = requireEditable(id, auth);
        applyFields(s, req);
        spellRepo.save(s);
        replaceClassLevels(s, req.getClassLevels());
        return mapper.toResponse(s, sclRepo.findBySpellId(id));
    }

    @Override
    public void delete(Long id, Authentication auth) {
        Spell s = requireEditable(id, auth);
        // Los niveles por clase y los vínculos con campañas se borran en cascada (V39).
        spellRepo.delete(s);
    }

    // ---------- Homebrew ----------

    @Override
    @Transactional(readOnly = true)
    public List<SpellListItem> mine(Authentication auth) {
        User user = userService.requireActive(auth);
        return toListItems(spellRepo.findByOwnerEmail(user.getEmail()));
    }

    @Override
    public void enableInCampaign(Long spellId, Long campaignId, Authentication auth) {
        access.ensureOwner(campaignId, auth);
        Campaign campaign = access.requireCampaign(campaignId);
        Spell s = spellRepo.findById(spellId).orElseThrow(() -> new NotFoundException("Conjuro no encontrado"));
        if (s.getOwner() == null) throw new IllegalArgumentException("Solo se pueden habilitar conjuros caseros");
        if (!s.getOwner().getEmail().equals(auth.getName())) {
            throw new ForbiddenException("Solo podés habilitar tus propios conjuros caseros");
        }
        if (!campaignSpellRepo.existsByCampaignIdAndSpellId(campaignId, spellId)) {
            campaignSpellRepo.save(CampaignSpell.builder().campaign(campaign).spell(s).build());
        }
    }

    @Override
    @Transactional(readOnly = true)
    public List<SpellListItem> listCampaignHomebrew(Long campaignId, Authentication auth) {
        access.ensureMember(campaignId, auth);
        List<Spell> spells = campaignSpellRepo.findAllByCampaignId(campaignId).stream()
                .map(CampaignSpell::getSpell)
                .toList();
        return toListItems(spells);
    }

    @Override
    public void disableInCampaign(Long campaignId, Long spellId, Authentication auth) {
        access.ensureOwner(campaignId, auth);
        campaignSpellRepo.deleteByCampaignIdAndSpellId(campaignId, spellId);
    }

    // ---------- helpers ----------

    /** Conjuros caseros: su autor o ADMIN. Conjuros oficiales: ADMIN. */
    private Spell requireEditable(Long id, Authentication auth) {
        User user = userService.requireActive(auth);
        Spell s = spellRepo.findById(id).orElseThrow(() -> new NotFoundException("Conjuro no encontrado"));
        boolean admin = UserService.isAdmin(user);
        boolean allowed = s.getOwner() == null ? admin : (admin || s.getOwner().getId().equals(user.getId()));
        if (!allowed) throw new ForbiddenException("No podés modificar este conjuro");
        return s;
    }

    private boolean canView(Spell s, Authentication auth) {
        if (auth == null || auth.getName() == null) return false;
        if (s.getOwner().getEmail().equals(auth.getName())) return true;
        boolean admin = userRepository.findByEmail(auth.getName()).map(UserService::isAdmin).orElse(false);
        return admin || campaignSpellRepo.isVisibleThroughCampaign(s.getId(), auth.getName());
    }

    private void applyFields(Spell s, SpellRequest req) {
        SpellSchool school = schoolRepo.findByCode(req.getSchoolCode())
                .orElseThrow(() -> new IllegalArgumentException("La escuela indicada no existe"));
        s.setSchool(school);
        if (req.getSubschoolId() != null) {
            SpellSubschool sub = subschoolRepo.findById(req.getSubschoolId())
                    .orElseThrow(() -> new IllegalArgumentException("La subescuela indicada no existe"));
            if (!sub.getSchool().getId().equals(school.getId())) {
                throw new IllegalArgumentException("La subescuela no pertenece a la escuela elegida");
            }
            s.setSubschool(sub);
        } else {
            s.setSubschool(null);
        }
        s.setName(req.getName().trim());
        s.setOriginalName(blankToNull(req.getOriginalName()));
        s.setTarget(blankToNull(req.getTarget()));
        s.setCastingTime(blankToNull(req.getCastingTime()));
        s.setRangeText(blankToNull(req.getRangeText()));
        s.setAreaText(blankToNull(req.getAreaText()));
        s.setDurationText(blankToNull(req.getDurationText()));
        s.setSavingThrow(blankToNull(req.getSavingThrow()));
        s.setSpellResistance(Boolean.TRUE.equals(req.getSpellResistance()));
        s.setComponentsV(Boolean.TRUE.equals(req.getComponentsV()));
        s.setComponentsS(Boolean.TRUE.equals(req.getComponentsS()));
        s.setComponentsM(Boolean.TRUE.equals(req.getComponentsM()));
        s.setComponentsF(Boolean.TRUE.equals(req.getComponentsF()));
        s.setComponentsDf(Boolean.TRUE.equals(req.getComponentsDf()));
        s.setMaterialDesc(blankToNull(req.getMaterialDesc()));
        s.setFocusDesc(blankToNull(req.getFocusDesc()));
        s.setDivineFocusDesc(blankToNull(req.getDivineFocusDesc()));
        s.setSource(blankToNull(req.getSource()));
        s.setSummary(blankToNull(req.getSummary()));
        s.setDescription(req.getDescription());
    }

    private void replaceClassLevels(Spell s, Map<String, Integer> classLevels) {
        sclRepo.deleteBySpellId(s.getId());
        sclRepo.flush();
        for (Map.Entry<String, Integer> e : classLevels.entrySet()) {
            SpellClass sc = classRepo.findByCode(e.getKey())
                    .orElseThrow(() -> new IllegalArgumentException("La clase " + e.getKey() + " no existe"));
            SpellClassLevel rel = new SpellClassLevel();
            rel.setId(new SpellClassLevelId(s.getId(), sc.getId()));
            rel.setSpell(s);
            rel.setSpellClass(sc);
            rel.setLevel(e.getValue());
            sclRepo.save(rel);
        }
    }

    private List<SpellListItem> toListItems(List<Spell> spells) {
        if (spells.isEmpty()) return List.of();
        Map<Long, List<SpellClassLevel>> levelsBySpell = sclRepo
                .findBySpellIdIn(spells.stream().map(Spell::getId).toList()).stream()
                .collect(Collectors.groupingBy(scl -> scl.getSpell().getId()));
        return spells.stream()
                .map(s -> mapper.toListItem(s, levelsBySpell.getOrDefault(s.getId(), List.of())))
                .toList();
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }
}
