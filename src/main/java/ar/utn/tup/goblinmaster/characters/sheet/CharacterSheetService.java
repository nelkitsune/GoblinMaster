package ar.utn.tup.goblinmaster.characters.sheet;

import ar.utn.tup.goblinmaster.campaigns.Campaign;
import ar.utn.tup.goblinmaster.campaigns.CampaignAccessService;
import ar.utn.tup.goblinmaster.campaigns.CampaignCharacter;
import ar.utn.tup.goblinmaster.campaigns.CampaignCharacterRepository;
import ar.utn.tup.goblinmaster.characters.Character;
import ar.utn.tup.goblinmaster.characters.sheet.dto.*;
import ar.utn.tup.goblinmaster.common.exception.BadRequestException;
import ar.utn.tup.goblinmaster.common.exception.ConflictException;
import ar.utn.tup.goblinmaster.common.exception.ForbiddenException;
import ar.utn.tup.goblinmaster.common.exception.NotFoundException;
import ar.utn.tup.goblinmaster.common.i18n.Messages;
import ar.utn.tup.goblinmaster.users.User;
import ar.utn.tup.goblinmaster.users.UserRepository;
import ar.utn.tup.goblinmaster.users.UserService;
import ar.utn.tup.goblinmaster.treasury.stream.TreasuryChanged;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.*;
import java.util.stream.Collectors;

/**
 * Ficha, atributos y notas de un personaje vistos desde una campaña. Todos los permisos se
 * resuelven acá, en el backend:
 * <ul>
 *   <li>Ver el personaje: el director siempre; los jugadores, los PJ y los PNJ que el director
 *       marcó visibles. Si no lo puede ver, la respuesta es 404 (no revela que existe).</li>
 *   <li>Editar la ficha y los atributos públicos: quien lo creó, su jugador o el director.</li>
 *   <li>Atributos secretos ({@code dmOnly}): solo el director de esta campaña.</li>
 *   <li>Notas: según {@link NoteVisibility}. Las edita su autor; el director además puede borrar
 *       las que puede leer.</li>
 *   <li>Con la campaña archivada todo es de solo lectura (409).</li>
 * </ul>
 */
@Service
public class CharacterSheetService {

    static final int MAX_ATTRIBUTES = 100;
    static final int MAX_NOTES = 500;

    private static final Set<NoteVisibility> DM_CAN_WRITE = EnumSet.of(
            NoteVisibility.DM_PRIVATE, NoteVisibility.SHARED, NoteVisibility.PLAYER_DM);
    private static final Set<NoteVisibility> PLAYER_CAN_WRITE = EnumSet.of(
            NoteVisibility.PERSONAL, NoteVisibility.SHARED, NoteVisibility.PLAYERS, NoteVisibility.PLAYER_DM);
    /** Notas que el director puede borrar (las que puede leer aunque no sean suyas). */
    private static final Set<NoteVisibility> DM_CAN_MODERATE = EnumSet.of(
            NoteVisibility.DM_PRIVATE, NoteVisibility.SHARED, NoteVisibility.PLAYER_DM);

    private final CampaignAccessService access;
    private final CampaignCharacterRepository links;
    private final CharacterAttributeRepository attributes;
    private final CharacterNoteRepository notes;
    private final UserService userService;
    private final UserRepository users;
    private final ApplicationEventPublisher events;
    private final ar.utn.tup.goblinmaster.common.images.ImageUrls imageUrls;

    public CharacterSheetService(CampaignAccessService access, CampaignCharacterRepository links,
                                 CharacterAttributeRepository attributes, CharacterNoteRepository notes,
                                 UserService userService, UserRepository users, ApplicationEventPublisher events,
                                 ar.utn.tup.goblinmaster.common.images.ImageUrls imageUrls) {
        this.imageUrls = imageUrls;
        this.access = access;
        this.links = links;
        this.attributes = attributes;
        this.notes = notes;
        this.userService = userService;
        this.users = users;
        this.events = events;
    }

    /** Quién mira, desde qué campaña y qué puede hacer con el personaje. */
    record Ctx(User me, Campaign campaign, CampaignCharacter link, Character character, boolean dm, boolean canManage) {
        boolean active() {
            return Boolean.TRUE.equals(campaign.getActive());
        }

        boolean isPlayerOfCharacter() {
            return character.getUser() != null && character.getUser().getId().equals(me.getId());
        }
    }

    Ctx resolve(Long campaignId, Long characterId, Authentication auth) {
        User me = userService.requireActive(auth);
        access.ensureMember(campaignId, auth);
        Campaign campaign = access.requireCampaign(campaignId);
        boolean dm = access.isOwner(campaignId, me.getEmail());
        CampaignCharacter link = links.findByCampaignIdAndCharacterId(campaignId, characterId)
                .filter(l -> l.getDeletedAt() == null && l.getCharacter().getDeletedAt() == null)
                .orElseThrow(() -> new NotFoundException(Messages.t("error.character.notFound")));
        Character ch = link.getCharacter();
        if (!dm && Boolean.TRUE.equals(ch.getIsNpc()) && !link.isVisibleToPlayers()) {
            throw new NotFoundException(Messages.t("error.character.notFound"));
        }
        boolean creator = ch.getCreatedBy() != null && ch.getCreatedBy().getId().equals(me.getId());
        boolean assigned = ch.getUser() != null && ch.getUser().getId().equals(me.getId());
        return new Ctx(me, campaign, link, ch, dm, dm || creator || assigned);
    }

    private static void requireActive(Ctx ctx) {
        if (!ctx.active()) throw new ConflictException(Messages.t("error.campaign.archived"));
    }

    // ---------------------------------------------------------------- ficha

    @Transactional(readOnly = true)
    public CharacterSheetResponse sheet(Long campaignId, Long characterId, Authentication auth) {
        Ctx ctx = resolve(campaignId, characterId, auth);
        Character ch = ctx.character();
        List<AttributeResponse> attrs = attributes.findForCampaign(characterId, campaignId).stream()
                .filter(a -> !a.isDmOnly() || ctx.dm())
                .map(a -> toDto(a, ctx))
                .toList();
        return new CharacterSheetResponse(
                ch.getId(), campaignId,
                ch.getUser() != null ? ch.getUser().getId() : null,
                ch.getUser() != null ? ch.getUser().getUsername() : null,
                ch.getName(), Boolean.TRUE.equals(ch.getIsNpc()), ch.getMaxHp(), ch.getBaseInitiative(),
                imageUrls.url(ch.getImage()), ch.getDescription(), ch.getRace(), ch.getCharacterClass(), ch.getLevel(),
                ch.getAffiliation(), ch.getLocation(), ch.getExtraInfo(), ch.getUpdatedAt(),
                ctx.link().isVisibleToPlayers(), ctx.dm(), ctx.canManage() && ctx.active(), !ctx.active(), attrs);
    }

    /** El director muestra u oculta el personaje (los PNJ) a los jugadores de la campaña. */
    @Transactional
    public void setVisibility(Long campaignId, Long characterId, boolean visible, Authentication auth) {
        access.ensureOwnerOfActive(campaignId, auth);
        Ctx ctx = resolve(campaignId, characterId, auth);
        ctx.link().setVisibleToPlayers(visible);
        links.save(ctx.link());
        // Un PNJ que aparece o desaparece cambia lo que los jugadores ven de la tesorería.
        events.publishEvent(TreasuryChanged.wallets(campaignId, Set.of()));
    }

    // ---------------------------------------------------------------- atributos

    @Transactional
    public AttributeResponse addAttribute(Long campaignId, Long characterId, AttributeRequest req, Authentication auth) {
        Ctx ctx = resolve(campaignId, characterId, auth);
        requireActive(ctx);
        requireAttributePermission(ctx, req.dmOnly());
        if (attributes.countByCharacterId(characterId) >= MAX_ATTRIBUTES) {
            throw new BadRequestException(Messages.t("error.attribute.limit", MAX_ATTRIBUTES));
        }
        int order = req.displayOrder() != null ? req.displayOrder()
                : attributes.findForCampaign(characterId, campaignId).stream()
                        .mapToInt(CharacterAttribute::getDisplayOrder).max().orElse(-1) + 1;
        CharacterAttribute a = CharacterAttribute.builder()
                .characterId(characterId)
                .campaignId(req.dmOnly() ? campaignId : null)
                .name(req.name().trim())
                .value(normalizeValue(req.valueType(), req.value()))
                .valueType(req.valueType())
                .displayOrder(Math.min(order, 10_000))
                .dmOnly(req.dmOnly())
                .build();
        return toDto(attributes.save(a), ctx);
    }

    @Transactional
    public AttributeResponse updateAttribute(Long campaignId, Long characterId, Long attributeId, AttributeRequest req,
                                             Authentication auth) {
        Ctx ctx = resolve(campaignId, characterId, auth);
        requireActive(ctx);
        CharacterAttribute a = requireVisibleAttribute(ctx, attributeId);
        requireAttributePermission(ctx, a.isDmOnly());
        if (req.dmOnly() != a.isDmOnly()) requireAttributePermission(ctx, true);
        a.setName(req.name().trim());
        a.setValueType(req.valueType());
        a.setValue(normalizeValue(req.valueType(), req.value()));
        if (req.displayOrder() != null) a.setDisplayOrder(req.displayOrder());
        a.setDmOnly(req.dmOnly());
        a.setCampaignId(req.dmOnly() ? campaignId : null);
        return toDto(attributes.save(a), ctx);
    }

    @Transactional
    public void deleteAttribute(Long campaignId, Long characterId, Long attributeId, Authentication auth) {
        Ctx ctx = resolve(campaignId, characterId, auth);
        requireActive(ctx);
        CharacterAttribute a = requireVisibleAttribute(ctx, attributeId);
        requireAttributePermission(ctx, a.isDmOnly());
        attributes.delete(a);
    }

    private CharacterAttribute requireVisibleAttribute(Ctx ctx, Long attributeId) {
        return attributes.findById(attributeId)
                .filter(a -> a.getCharacterId().equals(ctx.character().getId()))
                .filter(a -> a.getCampaignId() == null || a.getCampaignId().equals(ctx.campaign().getId()))
                .filter(a -> !a.isDmOnly() || ctx.dm())
                .orElseThrow(() -> new NotFoundException(Messages.t("error.attribute.notFound")));
    }

    private static void requireAttributePermission(Ctx ctx, boolean dmOnly) {
        if (dmOnly ? !ctx.dm() : !ctx.canManage()) {
            throw new ForbiddenException(Messages.t("error.attribute.forbidden"));
        }
    }

    /** Valida el valor según su tipo y lo guarda normalizado ("true"/"false", número sin espacios). */
    static String normalizeValue(AttributeValueType type, String raw) {
        String v = raw == null ? "" : raw.trim();
        switch (type) {
            case NUMBER -> {
                try {
                    return new BigDecimal(v.replace(',', '.')).stripTrailingZeros().toPlainString();
                } catch (NumberFormatException e) {
                    throw new BadRequestException(Messages.t("error.attribute.invalidNumber"));
                }
            }
            case BOOLEAN -> {
                if (!v.equalsIgnoreCase("true") && !v.equalsIgnoreCase("false")) {
                    throw new BadRequestException(Messages.t("error.attribute.invalidBoolean"));
                }
                return v.toLowerCase(Locale.ROOT);
            }
            default -> {
                return v;
            }
        }
    }

    private static AttributeResponse toDto(CharacterAttribute a, Ctx ctx) {
        boolean canEdit = ctx.active() && (a.isDmOnly() ? ctx.dm() : ctx.canManage());
        return new AttributeResponse(a.getId(), a.getName(), a.getValue(), a.getValueType(), a.getDisplayOrder(),
                a.isDmOnly(), a.getCampaignId() == null ? "CHARACTER" : "CAMPAIGN", canEdit);
    }

    // ---------------------------------------------------------------- notas

    @Transactional(readOnly = true)
    public List<NoteResponse> listNotes(Long campaignId, Long characterId, Authentication auth) {
        Ctx ctx = resolve(campaignId, characterId, auth);
        List<CharacterNote> visible = notes.findByCampaignIdAndCharacterIdOrderByCreatedAtDescIdDesc(campaignId, characterId)
                .stream().filter(n -> canRead(n, ctx)).toList();
        Map<Long, String> names = usernames(visible.stream().map(CharacterNote::getAuthorUserId));
        return visible.stream().map(n -> toDto(n, ctx, names)).toList();
    }

    @Transactional
    public NoteResponse addNote(Long campaignId, Long characterId, NoteRequest req, Authentication auth) {
        Ctx ctx = resolve(campaignId, characterId, auth);
        requireActive(ctx);
        requireWritableVisibility(ctx, req.visibility());
        if (notes.countByCampaignIdAndCharacterId(campaignId, characterId) >= MAX_NOTES) {
            throw new BadRequestException(Messages.t("error.note.limit", MAX_NOTES));
        }
        CharacterNote n = notes.save(CharacterNote.builder()
                .campaignId(campaignId)
                .characterId(characterId)
                .authorUserId(ctx.me().getId())
                .title(req.title().trim())
                .content(req.content().trim())
                .visibility(req.visibility())
                .build());
        return toDto(n, ctx, Map.of(ctx.me().getId(), ctx.me().getUsername()));
    }

    @Transactional
    public NoteResponse updateNote(Long campaignId, Long characterId, Long noteId, NoteRequest req, Authentication auth) {
        Ctx ctx = resolve(campaignId, characterId, auth);
        requireActive(ctx);
        CharacterNote n = requireReadableNote(ctx, noteId);
        if (!isAuthor(n, ctx)) throw new ForbiddenException(Messages.t("error.note.forbidden"));
        requireWritableVisibility(ctx, req.visibility());
        n.setTitle(req.title().trim());
        n.setContent(req.content().trim());
        n.setVisibility(req.visibility());
        return toDto(notes.save(n), ctx, Map.of(ctx.me().getId(), ctx.me().getUsername()));
    }

    @Transactional
    public void deleteNote(Long campaignId, Long characterId, Long noteId, Authentication auth) {
        Ctx ctx = resolve(campaignId, characterId, auth);
        requireActive(ctx);
        CharacterNote n = requireReadableNote(ctx, noteId);
        if (!canDelete(n, ctx)) throw new ForbiddenException(Messages.t("error.note.forbidden"));
        notes.delete(n);
    }

    private CharacterNote requireReadableNote(Ctx ctx, Long noteId) {
        return notes.findById(noteId)
                .filter(n -> n.getCampaignId().equals(ctx.campaign().getId()) && n.getCharacterId().equals(ctx.character().getId()))
                .filter(n -> canRead(n, ctx))
                .orElseThrow(() -> new NotFoundException(Messages.t("error.note.notFound")));
    }

    private void requireWritableVisibility(Ctx ctx, NoteVisibility v) {
        if (!(ctx.dm() ? DM_CAN_WRITE : PLAYER_CAN_WRITE).contains(v)) {
            throw new BadRequestException(Messages.t("error.note.visibilityNotAllowed"));
        }
        // Una nota "entre jugador y director" escrita por el director necesita un jugador que la lea.
        if (v == NoteVisibility.PLAYER_DM && ctx.dm()) {
            User player = ctx.character().getUser();
            if (player == null || !access.isMember(ctx.campaign().getId(), player.getEmail())) {
                throw new BadRequestException(Messages.t("error.note.noPlayer"));
            }
        }
    }

    private static boolean isAuthor(CharacterNote n, Ctx ctx) {
        return n.getAuthorUserId() != null && n.getAuthorUserId().equals(ctx.me().getId());
    }

    static boolean canRead(CharacterNote n, Ctx ctx) {
        boolean author = isAuthor(n, ctx);
        return switch (n.getVisibility()) {
            case DM_PRIVATE -> ctx.dm();
            case SHARED -> true;
            case PERSONAL -> author;
            case PLAYERS -> author || !ctx.dm();
            case PLAYER_DM -> author || ctx.dm() || ctx.isPlayerOfCharacter();
        };
    }

    private static boolean canDelete(CharacterNote n, Ctx ctx) {
        return ctx.active() && (isAuthor(n, ctx) || (ctx.dm() && DM_CAN_MODERATE.contains(n.getVisibility())));
    }

    private Map<Long, String> usernames(java.util.stream.Stream<Long> ids) {
        Set<Long> set = ids.filter(Objects::nonNull).collect(Collectors.toSet());
        if (set.isEmpty()) return Map.of();
        return users.findAllById(set).stream()
                .filter(User::isActive)
                .collect(Collectors.toMap(User::getId, User::getUsername, (a, b) -> a));
    }

    private static NoteResponse toDto(CharacterNote n, Ctx ctx, Map<Long, String> names) {
        return new NoteResponse(n.getId(), n.getTitle(), n.getContent(), n.getVisibility(), n.getAuthorUserId(),
                n.getAuthorUserId() == null ? null : names.get(n.getAuthorUserId()),
                n.getCreatedAt(), n.getUpdatedAt(), ctx.active() && isAuthor(n, ctx), canDelete(n, ctx));
    }
}
