package ar.utn.tup.goblinmaster.rules;

import ar.utn.tup.goblinmaster.campaigns.Campaign;
import ar.utn.tup.goblinmaster.campaigns.CampaignAccessService;
import ar.utn.tup.goblinmaster.common.exception.ForbiddenException;
import ar.utn.tup.goblinmaster.common.exception.NotFoundException;
import ar.utn.tup.goblinmaster.rules.dto.RuleCreateRequest;
import ar.utn.tup.goblinmaster.rules.dto.RuleResponse;
import ar.utn.tup.goblinmaster.rules.entity.CampaignRule;
import ar.utn.tup.goblinmaster.rules.repository.CampaignRuleRepository;
import ar.utn.tup.goblinmaster.users.User;
import ar.utn.tup.goblinmaster.users.UserRepository;
import ar.utn.tup.goblinmaster.users.UserService;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * Reglas oficiales (owner null, administradas por ADMIN) y caseras (homebrew, del usuario).
 * Una regla casera solo es visible para su autor, para ADMIN y para los miembros de las
 * campañas donde está habilitada.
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
            throw new ForbiddenException("Solo un administrador puede crear reglas oficiales");
        }
        Rule r = Rule.builder().owner(null).build();
        apply(r, req);
        return toResponse(rules.save(r));
    }

    @Transactional(readOnly = true)
    public List<RuleResponse> listMyRules(Authentication auth) {
        User user = userService.requireActive(auth);
        return rules.findByOwnerEmailOrderByNameAsc(user.getEmail()).stream().map(this::toResponse).toList();
    }

    @Transactional(readOnly = true)
    public List<RuleResponse> listOfficialRules() {
        return rules.findByOwnerIsNullOrderByNameAsc().stream().map(this::toResponse).toList();
    }

    @Transactional(readOnly = true)
    public RuleResponse getRule(Long id, Authentication auth) {
        Rule r = rules.findById(id).orElseThrow(() -> new NotFoundException("Regla no encontrada"));
        if (r.getOwner() != null && !canView(r, auth)) {
            throw new NotFoundException("Regla no encontrada");
        }
        return toResponse(r);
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
        access.ensureOwner(campaignId, auth);
        Campaign campaign = access.requireCampaign(campaignId);
        Rule r = rules.findById(ruleId).orElseThrow(() -> new NotFoundException("Regla no encontrada"));
        if (r.getOwner() == null) throw new IllegalArgumentException("Solo se pueden habilitar reglas caseras");
        if (!r.getOwner().getEmail().equals(auth.getName())) {
            throw new ForbiddenException("Solo podés habilitar tus propias reglas caseras");
        }
        if (!campaignRules.existsByCampaignIdAndRuleId(campaignId, ruleId)) {
            campaignRules.save(CampaignRule.builder().campaign(campaign).rule(r).build());
        }
    }

    @Transactional(readOnly = true)
    public List<RuleResponse> listCampaignHomebrew(Long campaignId, Authentication auth) {
        access.ensureMember(campaignId, auth);
        return campaignRules.findAllByCampaignId(campaignId).stream()
                .map(cr -> toResponse(cr.getRule()))
                .toList();
    }

    public void disableInCampaign(Long campaignId, Long ruleId, Authentication auth) {
        access.ensureOwner(campaignId, auth);
        campaignRules.deleteByCampaignIdAndRuleId(campaignId, ruleId);
    }

    // ---------- helpers ----------

    /** Reglas caseras: su autor. Reglas oficiales: ADMIN. */
    private Rule requireEditable(Long id, Authentication auth) {
        User user = userService.requireActive(auth);
        Rule r = rules.findById(id).orElseThrow(() -> new NotFoundException("Regla no encontrada"));
        boolean allowed = r.getOwner() == null
                ? UserService.isAdmin(user)
                : r.getOwner().getId().equals(user.getId());
        if (!allowed) throw new ForbiddenException("No podés modificar esta regla");
        return r;
    }

    private boolean canView(Rule r, Authentication auth) {
        if (auth == null || auth.getName() == null) return false;
        if (r.getOwner().getEmail().equals(auth.getName())) return true;
        boolean admin = users.findByEmail(auth.getName()).map(UserService::isAdmin).orElse(false);
        return admin || campaignRules.isVisibleThroughCampaign(r.getId(), auth.getName());
    }

    private static void apply(Rule r, RuleCreateRequest req) {
        r.setName(req.name().trim());
        r.setOriginalName(blankToNull(req.originalName()));
        r.setDescription(req.description());
        r.setPages(blankToNull(req.pages()));
        r.setBooks(blankToNull(req.books()));
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }

    private RuleResponse toResponse(Rule r) {
        return new RuleResponse(
                r.getId(), r.getName(), r.getOriginalName(), r.getDescription(), r.getPages(), r.getBooks(),
                r.getOwner() != null,
                r.getOwner() != null ? r.getOwner().getId() : null
        );
    }
}
