package ar.utn.tup.goblinmaster.dice;

import ar.utn.tup.goblinmaster.campaigns.CampaignAccessService;
import ar.utn.tup.goblinmaster.campaigns.CampaignCharacter;
import ar.utn.tup.goblinmaster.campaigns.CampaignCharacterRepository;
import ar.utn.tup.goblinmaster.campaigns.encounter.CampaignEncounterRepository;
import ar.utn.tup.goblinmaster.characters.Character;
import ar.utn.tup.goblinmaster.characters.sheet.AttributeValueType;
import ar.utn.tup.goblinmaster.characters.sheet.CharacterAttribute;
import ar.utn.tup.goblinmaster.characters.sheet.CharacterAttributeRepository;
import ar.utn.tup.goblinmaster.common.exception.BadRequestException;
import ar.utn.tup.goblinmaster.common.exception.ForbiddenException;
import ar.utn.tup.goblinmaster.common.exception.NotFoundException;
import ar.utn.tup.goblinmaster.common.i18n.Messages;
import ar.utn.tup.goblinmaster.dice.dto.*;
import ar.utn.tup.goblinmaster.dice.engine.DiceFormula;
import ar.utn.tup.goblinmaster.dice.engine.DiceFormulaException;
import ar.utn.tup.goblinmaster.dice.engine.DiceFormulaParser;
import ar.utn.tup.goblinmaster.dice.engine.DiceRoller;
import ar.utn.tup.goblinmaster.dice.engine.DiceRoller.Modifier;
import ar.utn.tup.goblinmaster.dice.engine.DiceRoller.Outcome;
import ar.utn.tup.goblinmaster.dice.engine.DiceRoller.Part;
import ar.utn.tup.goblinmaster.users.User;
import ar.utn.tup.goblinmaster.users.UserService;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Tiradas de dados. El cálculo lo hace el motor ({@link DiceFormulaParser} + {@link DiceRoller});
 * acá se resuelven los permisos:
 * <ul>
 *   <li>Generales: cualquiera (con sesión se guardan como PERSONAL; sin sesión, no).</li>
 *   <li>De campaña: los jugadores tiran públicas, con un PJ suyo o sin personaje; el director tira
 *       públicas o secretas, con cualquier personaje de la campaña o sin personaje.</li>
 *   <li>Grupales: solo el director.</li>
 *   <li>Las secretas se filtran en la consulta: para un jugador ni se leen de la base.</li>
 *   <li>Para los jugadores, un PNJ oculto sale sin nombre ni id.</li>
 * </ul>
 */
@Service
public class DiceRollService {

    static final int DEFAULT_LIMIT = 20;
    static final int MAX_LIMIT = 50;
    private static final TypeReference<List<Part>> PARTS = new TypeReference<>() {};

    private final DiceRoller roller;
    private final DiceRollRepository rolls;
    private final CampaignAccessService access;
    private final CampaignCharacterRepository links;
    private final CharacterAttributeRepository attributes;
    private final CampaignEncounterRepository encounters;
    private final UserService userService;
    private final ObjectMapper json;

    public DiceRollService(DiceRoller roller, DiceRollRepository rolls, CampaignAccessService access,
                           CampaignCharacterRepository links, CharacterAttributeRepository attributes,
                           CampaignEncounterRepository encounters, UserService userService, ObjectMapper json) {
        this.roller = roller;
        this.rolls = rolls;
        this.access = access;
        this.links = links;
        this.attributes = attributes;
        this.encounters = encounters;
        this.userService = userService;
        this.json = json;
    }

    // ---------------------------------------------------------------- generales

    /** Tirada general. Sin sesión ({@code auth} null) se calcula y se devuelve, sin guardar. */
    @Transactional
    public RollResponse rollGeneral(RollRequest req, Authentication auth) {
        DiceFormula formula = parse(req.formula());
        Outcome outcome = roll(formula, toModifiers(req.modifiers()));
        String label = blankToNull(req.label());
        if (auth == null) {
            RollResultResponse r = new RollResultResponse(null, null, false, outcome.formula(), outcome.total(), outcome.parts(), false);
            return new RollResponse(null, null, RollKind.SINGLE, RollVisibility.PERSONAL, label, formula.normalized(),
                    null, null, null, null, java.time.Instant.now(), List.of(r));
        }
        User me = userService.requireActive(auth);
        DiceRoll roll = DiceRoll.builder().createdBy(me).kind(RollKind.SINGLE).visibility(RollVisibility.PERSONAL)
                .label(label).baseFormula(formula.normalized()).build();
        roll.addResult(result(outcome, null, null, false));
        return toDto(rolls.save(roll), Set.of());
    }

    @Transactional(readOnly = true)
    public List<RollResponse> personalHistory(Integer limit, Long before, Authentication auth) {
        User me = userService.requireActive(auth);
        return load(rolls.findPersonalPage(me.getId(), before, page(limit)), Set.of());
    }

    @Transactional
    public void clearPersonalHistory(Authentication auth) {
        rolls.deletePersonal(userService.requireActive(auth).getId());
    }

    // ---------------------------------------------------------------- campaña

    @Transactional
    public RollResponse rollInCampaign(Long campaignId, CampaignRollRequest req, Authentication auth) {
        access.ensureMemberOfActive(campaignId, auth);
        User me = userService.requireActive(auth);
        boolean dm = access.isOwner(campaignId, me.getEmail());
        RollVisibility visibility = campaignVisibility(req.visibility(), dm);
        DiceFormula formula = parse(req.formula());

        Character ch = null;
        if (req.characterId() != null) {
            CampaignCharacter link = requireLink(campaignId, req.characterId());
            ch = link.getCharacter();
            // Un jugador solo tira con sus propios PJ (así tampoco puede "descubrir" un PNJ oculto).
            boolean own = ch.getUser() != null && ch.getUser().getId().equals(me.getId());
            if (!dm && !own) throw new ForbiddenException(Messages.t("error.dice.characterNotAllowed"));
        }
        DiceRoll roll = DiceRoll.builder().campaignId(campaignId).createdBy(me).kind(RollKind.SINGLE)
                .visibility(visibility).label(blankToNull(req.label())).baseFormula(formula.normalized())
                .encounterRound(req.inCombat() ? currentRound(campaignId) : null).build();
        Outcome outcome = roll(formula, toModifiers(req.modifiers()));
        roll.addResult(result(outcome, ch == null ? null : ch.getId(), ch == null ? null : ch.getName(), false));
        return toDto(rolls.save(roll), dm ? Set.of() : hiddenNpcIds(campaignId));
    }

    @Transactional
    public RollResponse rollGroup(Long campaignId, GroupRollRequest req, Authentication auth) {
        access.ensureOwnerOfActive(campaignId, auth);
        User me = userService.requireActive(auth);
        RollVisibility visibility = campaignVisibility(req.visibility(), true);
        DiceFormula formula = parse(req.formula());
        String attributeName = blankToNull(req.attributeName());
        List<Modifier> common = toModifiers(req.modifiers());

        DiceRoll roll = DiceRoll.builder().campaignId(campaignId).createdBy(me).kind(RollKind.GROUP)
                .visibility(visibility).label(blankToNull(req.label())).baseFormula(formula.normalized())
                .attributeName(attributeName).encounterRound(req.inCombat() ? currentRound(campaignId) : null).build();

        for (GroupTargetRequest target : req.targets()) {
            Long characterId = null;
            String name = blankToNull(target.name());
            List<Modifier> mods = new ArrayList<>();
            boolean missing = false;
            if (target.characterId() != null) {
                Character ch = requireLink(campaignId, target.characterId()).getCharacter();
                characterId = ch.getId();
                name = ch.getName();
                if (attributeName != null) {
                    // Los atributos secretos solo cuentan en una tirada secreta: una pública revelaría su valor.
                    Optional<Integer> value = numericAttribute(ch.getId(), campaignId, attributeName, visibility == RollVisibility.SECRET);
                    if (value.isPresent()) mods.add(new Modifier(attributeName, value.get()));
                    else missing = true;
                }
            } else if (name == null) {
                throw new BadRequestException(Messages.t("error.dice.targetRequired"));
            } else if (attributeName != null) {
                missing = true;
            }
            mods.addAll(common);
            mods.addAll(toModifiers(target.modifiers()));
            roll.addResult(result(roll(formula, mods), characterId, name, missing));
        }
        return toDto(rolls.save(roll), Set.of());
    }

    @Transactional(readOnly = true)
    public List<RollResponse> campaignHistory(Long campaignId, String filter, Integer limit, Long before, Authentication auth) {
        access.ensureMember(campaignId, auth);
        User me = userService.requireActive(auth);
        boolean dm = access.isOwner(campaignId, me.getEmail());
        String f = filter == null ? "all" : filter.toLowerCase(Locale.ROOT);
        Collection<RollVisibility> visibilities;
        Long author = null;
        switch (f) {
            case "all" -> visibilities = dm ? EnumSet.of(RollVisibility.PUBLIC, RollVisibility.SECRET) : EnumSet.of(RollVisibility.PUBLIC);
            case "public" -> visibilities = EnumSet.of(RollVisibility.PUBLIC);
            case "secret" -> {
                if (!dm) throw new ForbiddenException(Messages.t("error.dice.secretOwnerOnly"));
                visibilities = EnumSet.of(RollVisibility.SECRET);
            }
            case "mine" -> {
                visibilities = dm ? EnumSet.of(RollVisibility.PUBLIC, RollVisibility.SECRET) : EnumSet.of(RollVisibility.PUBLIC);
                author = me.getId();
            }
            default -> throw new BadRequestException(Messages.t("error.dice.invalidFilter"));
        }
        List<Long> ids = rolls.findCampaignPage(campaignId, visibilities, author, before, page(limit));
        return load(ids, dm ? Set.of() : hiddenNpcIds(campaignId));
    }

    @Transactional(readOnly = true)
    public RollResponse campaignRoll(Long campaignId, Long rollId, Authentication auth) {
        access.ensureMember(campaignId, auth);
        boolean dm = access.isOwner(campaignId, userService.requireActive(auth).getEmail());
        Collection<RollVisibility> visibilities = dm ? EnumSet.of(RollVisibility.PUBLIC, RollVisibility.SECRET) : EnumSet.of(RollVisibility.PUBLIC);
        DiceRoll roll = rolls.findInCampaign(rollId, campaignId, visibilities)
                .orElseThrow(() -> new NotFoundException(Messages.t("error.dice.notFound")));
        return toDto(roll, dm ? Set.of() : hiddenNpcIds(campaignId));
    }

    // ---------------------------------------------------------------- helpers

    private static RollVisibility campaignVisibility(RollVisibility requested, boolean dm) {
        RollVisibility v = requested == null ? RollVisibility.PUBLIC : requested;
        if (v == RollVisibility.PERSONAL) throw new BadRequestException(Messages.t("error.dice.invalidVisibility"));
        if (v == RollVisibility.SECRET && !dm) throw new ForbiddenException(Messages.t("error.dice.secretOwnerOnly"));
        return v;
    }

    private CampaignCharacter requireLink(Long campaignId, Long characterId) {
        return links.findByCampaignIdAndCharacterId(campaignId, characterId)
                .filter(l -> l.getDeletedAt() == null && l.getCharacter().getDeletedAt() == null)
                .orElseThrow(() -> new BadRequestException(Messages.t("error.dice.characterNotInCampaign")));
    }

    private Integer currentRound(Long campaignId) {
        return encounters.findRoundByCampaignId(campaignId).orElse(null);
    }

    /** Valor del atributo numérico por nombre (sin distinguir mayúsculas), redondeado a entero. */
    private Optional<Integer> numericAttribute(Long characterId, Long campaignId, String name, boolean includeSecret) {
        return attributes.findForCampaign(characterId, campaignId).stream()
                .filter(a -> a.getValueType() == AttributeValueType.NUMBER)
                .filter(a -> includeSecret || !a.isDmOnly())
                .filter(a -> a.getName().trim().equalsIgnoreCase(name.trim()))
                // Si hay dos con el mismo nombre, el secreto (de esta campaña) gana sobre el público.
                .sorted(Comparator.comparing(CharacterAttribute::isDmOnly).reversed())
                .findFirst()
                .map(a -> new BigDecimal(a.getValue()).setScale(0, RoundingMode.HALF_UP))
                .filter(v -> v.abs().compareTo(BigDecimal.valueOf(DiceRoller.MAX_MODIFIER_VALUE)) <= 0)
                .map(BigDecimal::intValue);
    }

    /** PNJ de la campaña que los jugadores no ven: en sus respuestas salen anónimos. */
    private Set<Long> hiddenNpcIds(Long campaignId) {
        return links.findAllByCampaignId(campaignId).stream()
                .filter(l -> Boolean.TRUE.equals(l.getCharacter().getIsNpc()) && !l.isVisibleToPlayers())
                .map(l -> l.getCharacter().getId())
                .collect(Collectors.toSet());
    }

    private static DiceFormula parse(String formula) {
        try {
            return DiceFormulaParser.parse(formula);
        } catch (DiceFormulaException e) {
            throw new BadRequestException(Messages.t("error.dice." + e.code(), e.args()));
        }
    }

    private Outcome roll(DiceFormula formula, List<Modifier> modifiers) {
        try {
            return roller.roll(formula, modifiers);
        } catch (DiceFormulaException e) {
            throw new BadRequestException(Messages.t("error.dice." + e.code(), e.args()));
        }
    }

    private static List<Modifier> toModifiers(List<ModifierRequest> list) {
        if (list == null) return List.of();
        return list.stream().map(m -> new Modifier(blankToNull(m.label()), m.value())).toList();
    }

    private DiceRollResult result(Outcome outcome, Long characterId, String name, boolean missing) {
        try {
            return DiceRollResult.builder().characterId(characterId).targetName(name).formula(outcome.formula())
                    .total(outcome.total()).breakdown(json.writeValueAsString(outcome.parts())).attributeMissing(missing).build();
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("No se pudo guardar el desglose", e);
        }
    }

    private static PageRequest page(Integer limit) {
        int n = limit == null ? DEFAULT_LIMIT : limit;
        if (n < 1 || n > MAX_LIMIT) throw new BadRequestException(Messages.t("error.dice.invalidLimit", MAX_LIMIT));
        return PageRequest.of(0, n);
    }

    private List<RollResponse> load(List<Long> ids, Set<Long> hidden) {
        if (ids.isEmpty()) return List.of();
        Map<Long, DiceRoll> byId = rolls.findWithResults(ids).stream().collect(Collectors.toMap(DiceRoll::getId, Function.identity()));
        return ids.stream().map(byId::get).filter(Objects::nonNull).map(r -> toDto(r, hidden)).toList();
    }

    private RollResponse toDto(DiceRoll r, Set<Long> hidden) {
        List<RollResultResponse> results = r.getResults().stream().map(x -> {
            boolean masked = x.getCharacterId() != null && hidden.contains(x.getCharacterId());
            return new RollResultResponse(masked ? null : x.getCharacterId(), masked ? null : x.getTargetName(), masked,
                    x.getFormula(), x.getTotal(), parts(x.getBreakdown()), x.isAttributeMissing());
        }).toList();
        User author = r.getCreatedBy();
        return new RollResponse(r.getId(), r.getCampaignId(), r.getKind(), r.getVisibility(), r.getLabel(), r.getBaseFormula(),
                r.getAttributeName(), r.getEncounterRound(),
                author != null ? author.getId() : null,
                author != null && author.isActive() ? author.getUsername() : null,
                r.getCreatedAt(), results);
    }

    private List<Part> parts(String breakdown) {
        try {
            return json.readValue(breakdown, PARTS);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Desglose ilegible", e);
        }
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }
}
