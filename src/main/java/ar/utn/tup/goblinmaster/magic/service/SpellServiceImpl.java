package ar.utn.tup.goblinmaster.magic.service;

import ar.utn.tup.goblinmaster.campaigns.Campaign;
import ar.utn.tup.goblinmaster.campaigns.CampaignAccessService;
import ar.utn.tup.goblinmaster.common.exception.ForbiddenException;
import ar.utn.tup.goblinmaster.common.exception.NotFoundException;
import ar.utn.tup.goblinmaster.common.i18n.AppLocale;
import ar.utn.tup.goblinmaster.common.i18n.Messages;
import ar.utn.tup.goblinmaster.common.i18n.SearchPattern;
import ar.utn.tup.goblinmaster.common.i18n.TranslationInput;
import ar.utn.tup.goblinmaster.magic.dto.SpellListItem;
import ar.utn.tup.goblinmaster.magic.dto.SpellRequest;
import ar.utn.tup.goblinmaster.magic.dto.SpellResponse;
import ar.utn.tup.goblinmaster.magic.dto.SpellTextDto;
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
 * <p>
 * Los textos se devuelven en el idioma de la petición ({@link AppLocale#current()}), con
 * respaldo en el otro idioma.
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
        return mapper.toResponse(s, sclRepo.findBySpellId(s.getId()), AppLocale.current());
    }

    @Override
    @Transactional(readOnly = true)
    public SpellResponse get(Long id, Authentication auth) {
        Spell s = requireVisible(id, auth);
        return mapper.toResponse(s, sclRepo.findBySpellId(id), AppLocale.current());
    }

    @Override
    @Transactional(readOnly = true)
    public Map<String, SpellTextDto> translations(Long id, Authentication auth) {
        return mapper.toTextDtos(requireEditable(id, auth));
    }

    /**
     * official=true: solo oficiales. Sin ese filtro, un usuario autenticado ve además
     * sus conjuros caseros; un visitante ve solo los oficiales.
     */
    @Override
    @Transactional(readOnly = true)
    public List<SpellListItem> search(String q, Boolean official, Authentication auth) {
        String pattern = SearchPattern.contains(q);
        String lang = AppLocale.current();
        boolean authenticated = auth != null && !(auth instanceof AnonymousAuthenticationToken);
        List<Spell> spells = Boolean.TRUE.equals(official) || !authenticated
                ? spellRepo.searchOfficial(pattern, lang)
                : spellRepo.searchOfficialAndOwn(pattern, auth.getName(), lang);
        return toListItems(spells, lang);
    }

    @Override
    @Transactional(readOnly = true)
    public List<SpellListItem> getBySpellClass(Long spellClassId) {
        String lang = AppLocale.current();
        return toListItems(spellRepo.findOfficialBySpellClassId(spellClassId, lang), lang);
    }

    @Override
    @Transactional(readOnly = true)
    public List<SpellListItem> getBySpellClassAndLevel(Long spellClassId, Integer level) {
        String lang = AppLocale.current();
        return toListItems(spellRepo.findOfficialBySpellClassIdAndLevel(spellClassId, level, lang), lang);
    }

    @Override
    public SpellResponse update(Long id, SpellRequest req, Authentication auth) {
        Spell s = requireEditable(id, auth);
        applyFields(s, req);
        spellRepo.save(s);
        replaceClassLevels(s, req.getClassLevels());
        return mapper.toResponse(s, sclRepo.findBySpellId(id), AppLocale.current());
    }

    @Override
    public void delete(Long id, Authentication auth) {
        Spell s = requireEditable(id, auth);
        // Traducciones, niveles por clase y vínculos con campañas se borran en cascada.
        spellRepo.delete(s);
    }

    // ---------- Homebrew ----------

    @Override
    @Transactional(readOnly = true)
    public List<SpellListItem> mine(Authentication auth) {
        User user = userService.requireActive(auth);
        String lang = AppLocale.current();
        return toListItems(spellRepo.findByOwnerEmail(user.getEmail(), lang), lang);
    }

    @Override
    public void enableInCampaign(Long spellId, Long campaignId, Authentication auth) {
        access.ensureOwner(campaignId, auth);
        Campaign campaign = access.requireCampaign(campaignId);
        Spell s = spellRepo.findById(spellId).orElseThrow(SpellServiceImpl::notFound);
        if (s.getOwner() == null) throw new IllegalArgumentException(Messages.t("error.spell.enableOfficial"));
        if (!s.getOwner().getEmail().equals(auth.getName())) {
            throw new ForbiddenException(Messages.t("error.spell.enableNotOwner"));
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
        return toListItems(spells, AppLocale.current());
    }

    @Override
    public void disableInCampaign(Long campaignId, Long spellId, Authentication auth) {
        access.ensureOwner(campaignId, auth);
        campaignSpellRepo.deleteByCampaignIdAndSpellId(campaignId, spellId);
    }

    // ---------- helpers ----------

    private static NotFoundException notFound() {
        return new NotFoundException(Messages.t("error.spell.notFound"));
    }

    private Spell requireVisible(Long id, Authentication auth) {
        Spell s = spellRepo.findById(id).orElseThrow(SpellServiceImpl::notFound);
        if (s.getOwner() != null && !canView(s, auth)) throw notFound();
        return s;
    }

    /** Conjuros caseros: su autor o ADMIN. Conjuros oficiales: ADMIN. */
    private Spell requireEditable(Long id, Authentication auth) {
        User user = userService.requireActive(auth);
        Spell s = spellRepo.findById(id).orElseThrow(SpellServiceImpl::notFound);
        boolean admin = UserService.isAdmin(user);
        boolean allowed = s.getOwner() == null ? admin : (admin || s.getOwner().getId().equals(user.getId()));
        if (!allowed) throw new ForbiddenException(Messages.t("error.spell.forbidden"));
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
                .orElseThrow(() -> new IllegalArgumentException(Messages.t("error.spell.schoolNotFound")));
        s.setSchool(school);
        if (req.getSubschoolId() != null) {
            SpellSubschool sub = subschoolRepo.findById(req.getSubschoolId())
                    .orElseThrow(() -> new IllegalArgumentException(Messages.t("error.spell.subschoolNotFound")));
            if (!sub.getSchool().getId().equals(school.getId())) {
                throw new IllegalArgumentException(Messages.t("error.spell.subschoolMismatch"));
            }
            s.setSubschool(sub);
        } else {
            s.setSubschool(null);
        }
        s.setSpellResistance(Boolean.TRUE.equals(req.getSpellResistance()));
        s.setComponentsV(Boolean.TRUE.equals(req.getComponentsV()));
        s.setComponentsS(Boolean.TRUE.equals(req.getComponentsS()));
        s.setComponentsM(Boolean.TRUE.equals(req.getComponentsM()));
        s.setComponentsF(Boolean.TRUE.equals(req.getComponentsF()));
        s.setComponentsDf(Boolean.TRUE.equals(req.getComponentsDf()));

        Map<String, SpellTextDto> texts = TranslationInput.clean(req.getTranslations(), SpellTextDto::getName,
                d -> TranslationInput.allBlank(d.getName(), d.getCastingTime(), d.getRangeText(), d.getAreaText(),
                        d.getDurationText(), d.getSavingThrow(), d.getTarget(), d.getMaterialDesc(),
                        d.getFocusDesc(), d.getDivineFocusDesc(), d.getSummary(), d.getDescription(),
                        d.getSource()));
        s.getTranslations().keySet().retainAll(texts.keySet());
        texts.forEach((lang, dto) -> s.getTranslations().put(lang, SpellMapper.toText(dto)));
    }

    private void replaceClassLevels(Spell s, Map<String, Integer> classLevels) {
        sclRepo.deleteBySpellId(s.getId());
        sclRepo.flush();
        for (Map.Entry<String, Integer> e : classLevels.entrySet()) {
            SpellClass sc = classRepo.findByCode(e.getKey())
                    .orElseThrow(() -> new IllegalArgumentException(Messages.t("error.spell.classNotFound", e.getKey())));
            SpellClassLevel rel = new SpellClassLevel();
            rel.setId(new SpellClassLevelId(s.getId(), sc.getId()));
            rel.setSpell(s);
            rel.setSpellClass(sc);
            rel.setLevel(e.getValue());
            sclRepo.save(rel);
        }
    }

    private List<SpellListItem> toListItems(List<Spell> spells, String lang) {
        if (spells.isEmpty()) return List.of();
        Map<Long, List<SpellClassLevel>> levelsBySpell = sclRepo
                .findBySpellIdIn(spells.stream().map(Spell::getId).toList()).stream()
                .collect(Collectors.groupingBy(scl -> scl.getSpell().getId()));
        return spells.stream()
                .map(s -> mapper.toListItem(s, levelsBySpell.getOrDefault(s.getId(), List.of()), lang))
                .toList();
    }
}
