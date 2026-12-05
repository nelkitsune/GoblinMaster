package ar.utn.tup.goblinmaster.rules;

import ar.utn.tup.goblinmaster.common.exception.BadRequestException;
import ar.utn.tup.goblinmaster.campaigns.Campaign;
import ar.utn.tup.goblinmaster.campaigns.CampaignAccessService;
import ar.utn.tup.goblinmaster.common.exception.ForbiddenException;
import ar.utn.tup.goblinmaster.common.exception.NotFoundException;
import ar.utn.tup.goblinmaster.common.i18n.AppLocale;
import ar.utn.tup.goblinmaster.common.i18n.Localized;
import ar.utn.tup.goblinmaster.common.i18n.LocalizedSort;
import ar.utn.tup.goblinmaster.common.i18n.Messages;
import ar.utn.tup.goblinmaster.common.i18n.TranslationInput;
import ar.utn.tup.goblinmaster.rules.dto.RuleCreateRequest;
import ar.utn.tup.goblinmaster.rules.dto.RuleResponse;
import ar.utn.tup.goblinmaster.rules.dto.RuleTextDto;
import ar.utn.tup.goblinmaster.rules.entity.CampaignRule;
import ar.utn.tup.goblinmaster.rules.repository.CampaignRuleRepository;
import ar.utn.tup.goblinmaster.users.User;
import ar.utn.tup.goblinmaster.users.UserRepository;
import ar.utn.tup.goblinmaster.users.UserService;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static ar.utn.tup.goblinmaster.common.i18n.TranslationInput.blankToNull;

/**
 * Reglas oficiales (owner null, administradas por ADMIN) y caseras (homebrew, del usuario).
 * Una regla casera solo es visible para su autor, para ADMIN y para los miembros de las
 * campañas donde está habilitada.
 * <p>
 * Los textos se devuelven en el idioma de la petición ({@link AppLocale#current()}), con
 * respaldo en el otro idioma.
 */
@Service
@Transactional
public class RuleService {

    private final RuleRepository rules;
    private final UserRepository users;
    private final UserService userService;
    private final CampaignAccessService access;
    private final CampaignRuleRepository campaignRules;

    public RuleService(RuleRepository rules, UserRepository users, UserService userService,
                       CampaignAccessService access, CampaignRuleRepository campaignRules) {
        this.rules = rules;
        this.users = users;
        this.userService = userService;
        this.access = access;
        this.campaignRules = campaignRules;
    }

    public RuleResponse createCustomRule(RuleCreateRequest req, Authentication auth) {
        User user = userService.requireActive(auth);
        Rule r = Rule.builder().owner(user).build();
        apply(r, req);
        return toResponse(rules.save(r));
    }

    public RuleResponse createOfficialRule(RuleCreateRequest req, Authentication auth) {
        User user = userService.requireActive(auth);
        if (!UserService.isAdmin(user)) {
            throw new ForbiddenException(Messages.t("error.rule.officialAdminOnly"));
        }
        Rule r = Rule.builder().owner(null).build();
        apply(r, req);
        return toResponse(rules.save(r));
    }

    @Transactional(readOnly = true)
    public List<RuleResponse> listMyRules(Authentication auth) {
        User user = userService.requireActive(auth);
        return rules.findByOwnerEmail(user.getEmail(), AppLocale.current()).stream().map(this::toResponse).toList();
    }

    @Transactional(readOnly = true)
    public List<RuleResponse> listOfficialRules() {
        return rules.findOfficial(AppLocale.current()).stream().map(this::toResponse).toList();
    }

    @Transactional(readOnly = true)
    public RuleResponse getRule(Long id, Authentication auth) {
        Rule r = rules.findById(id).orElseThrow(RuleService::notFound);
        if (r.getOwner() != null && !canView(r, auth)) throw notFound();
        return toResponse(r);
    }

    /** Traducciones guardadas, por idioma, para el formulario de edición. */
    @Transactional(readOnly = true)
    public Map<String, RuleTextDto> translations(Long id, Authentication auth) {
        Rule r = requireEditable(id, auth);
        Map<String, RuleTextDto> out = new LinkedHashMap<>();
        r.getTranslations().forEach((lang, t) ->
                out.put(lang, new RuleTextDto(t.getName(), t.getDescription(), t.getBooks(), t.getPages())));
        return out;
    }

    public RuleResponse updateRule(Long id, RuleCreateRequest req, Authentication auth) {
        Rule r = requireEditable(id, auth);
        apply(r, req);
        return toResponse(rules.save(r));
    }

    public void deleteRule(Long id, Authentication auth) {
        Rule r = requireEditable(id, auth);
        rules.delete(r);
    }

    // ---------- Homebrew en campañas ----------

    public void enableInCampaign(Long ruleId, Long campaignId, Authentication auth) {
        access.ensureOwnerOfActive(campaignId, auth);
        Campaign campaign = access.requireCampaign(campaignId);
        Rule r = rules.findById(ruleId).orElseThrow(RuleService::notFound);
        if (r.getOwner() == null) throw new BadRequestException(Messages.t("error.rule.enableOfficial"));
        if (!r.getOwner().getEmail().equals(auth.getName())) {
            throw new ForbiddenException(Messages.t("error.rule.enableNotOwner"));
        }
        if (!campaignRules.existsByCampaignIdAndRuleId(campaignId, ruleId)) {
            campaignRules.save(CampaignRule.builder().campaign(campaign).rule(r).build());
        }
    }

    @Transactional(readOnly = true)
    public List<RuleResponse> listCampaignHomebrew(Long campaignId, Authentication auth) {
        access.ensureMember(campaignId, auth);
        String lang = AppLocale.current();
        return campaignRules.findAllByCampaignId(campaignId).stream()
                .map(cr -> toResponse(cr.getRule()))
                .sorted(LocalizedSort.byName(lang, RuleResponse::name))
                .toList();
    }

    public void disableInCampaign(Long campaignId, Long ruleId, Authentication auth) {
        access.ensureOwnerOfActive(campaignId, auth);
        campaignRules.deleteByCampaignIdAndRuleId(campaignId, ruleId);
    }

    // ---------- helpers ----------

    private static NotFoundException notFound() {
        return new NotFoundException(Messages.t("error.rule.notFound"));
    }

    /** Reglas caseras: su autor o ADMIN (moderación), igual que conjuros y dotes. Reglas oficiales: ADMIN. */
    private Rule requireEditable(Long id, Authentication auth) {
        User user = userService.requireActive(auth);
        Rule r = rules.findById(id).orElseThrow(RuleService::notFound);
        boolean admin = UserService.isAdmin(user);
        boolean allowed = r.getOwner() == null ? admin : (admin || r.getOwner().getId().equals(user.getId()));
        if (!allowed) throw new ForbiddenException(Messages.t("error.rule.forbidden"));
        return r;
    }

    private boolean canView(Rule r, Authentication auth) {
        if (auth == null || auth.getName() == null) return false;
        if (r.getOwner().getEmail().equals(auth.getName())) return true;
        boolean admin = users.findByEmail(auth.getName()).map(UserService::isAdmin).orElse(false);
        return admin || campaignRules.isVisibleThroughCampaign(r.getId(), auth.getName());
    }

    private static void apply(Rule r, RuleCreateRequest req) {
        Map<String, RuleTextDto> texts = TranslationInput.clean(req.translations(), RuleTextDto::name,
                d -> TranslationInput.allBlank(d.name(), d.description(), d.books(), d.pages()));
        for (Map.Entry<String, RuleTextDto> e : texts.entrySet()) {
            String description = e.getValue().description();
            if (description == null || description.isBlank()) {
                throw new BadRequestException(Messages.t("error.rule.descriptionRequired", e.getKey()));
            }
        }
        r.getTranslations().keySet().retainAll(texts.keySet());
        texts.forEach((lang, d) -> r.getTranslations().put(lang, RuleText.builder()
                .name(d.name().trim())
                .description(d.description())
                .books(blankToNull(d.books()))
                .pages(blankToNull(d.pages()))
                .build()));
    }

    private RuleResponse toResponse(Rule r) {
        String lang = AppLocale.current();
        Localized<RuleText> t = Localized.of(r.getTranslations(), lang);
        return new RuleResponse(
                r.getId(),
                t.text(RuleText::getName),
                t.otherText(RuleText::getName),
                t.text(RuleText::getDescription),
                t.text(RuleText::getPages),
                t.text(RuleText::getBooks),
                r.getOwner() != null,
                r.getOwner() != null ? r.getOwner().getId() : null,
                t.locale(),
                Localized.available(r.getTranslations(), RuleText::getName)
        );
    }
}
