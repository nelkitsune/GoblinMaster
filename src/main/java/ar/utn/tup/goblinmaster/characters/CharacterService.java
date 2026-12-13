package ar.utn.tup.goblinmaster.characters;

import ar.utn.tup.goblinmaster.common.exception.BadRequestException;
import ar.utn.tup.goblinmaster.common.i18n.Messages;
import ar.utn.tup.goblinmaster.campaigns.Campaign;
import ar.utn.tup.goblinmaster.campaigns.CampaignAccessService;
import ar.utn.tup.goblinmaster.campaigns.CampaignCharacter;
import ar.utn.tup.goblinmaster.campaigns.CampaignCharacterRepository;
import ar.utn.tup.goblinmaster.characters.dto.CharacterCreateRequest;
import ar.utn.tup.goblinmaster.characters.dto.CharacterResponse;
import ar.utn.tup.goblinmaster.common.exception.ForbiddenException;
import ar.utn.tup.goblinmaster.common.exception.NotFoundException;
import ar.utn.tup.goblinmaster.users.User;
import ar.utn.tup.goblinmaster.users.UserRepository;
import ar.utn.tup.goblinmaster.users.UserService;
import ar.utn.tup.goblinmaster.treasury.stream.TreasuryChanged;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Set;
import java.time.Instant;
import java.util.List;

/**
 * Permisos sobre un personaje:
 * - Verlo, editarlo o borrarlo: quien lo creó, el jugador asignado o el dueño de una
 *   campaña en la que el personaje participa.
 * - Sumarlo a una campaña: quien lo creó o el jugador asignado, siempre que participe
 *   de esa campaña. Si tiene jugador asignado, ese jugador debe ser miembro.
 */
@Service
public class CharacterService {

    private final CharacterRepository characters;
    private final UserRepository users;
    private final UserService userService;
    private final CampaignAccessService access;
    private final CampaignCharacterRepository campaignCharacters;
    private final ApplicationEventPublisher events;
    private final ar.utn.tup.goblinmaster.common.images.ImageUrls imageUrls;

    public CharacterService(CharacterRepository characters, UserRepository users, UserService userService,
                            CampaignAccessService access, CampaignCharacterRepository campaignCharacters,
                            ApplicationEventPublisher events,
                            ar.utn.tup.goblinmaster.common.images.ImageUrls imageUrls) {
        this.imageUrls = imageUrls;
        this.characters = characters;
        this.users = users;
        this.userService = userService;
        this.access = access;
        this.campaignCharacters = campaignCharacters;
        this.events = events;
    }

    @Transactional
    public CharacterResponse create(CharacterCreateRequest req, Authentication auth) {
        User me = userService.requireActive(auth);
        User assigned = resolveAssignedUser(req, me);
        Character c = Character.builder()
                .user(assigned)
                .createdBy(me)
                .name(req.name().trim())
                .maxHp(req.maxHp())
                .baseInitiative(req.baseInitiative())
                .isNpc(assigned == null)
                .build();
        applySheet(c, req);
        return toDto(characters.save(c));
    }

    @Transactional(readOnly = true)
    public List<CharacterResponse> list(Authentication auth) {
        User me = userService.requireActive(auth);
        return characters.findVisibleForUser(me.getId()).stream().map(this::toDto).toList();
    }

    @Transactional(readOnly = true)
    public CharacterResponse get(Long id, Authentication auth) {
        Character c = requireReadable(id, auth);
        return toDto(c);
    }

    @Transactional
    public CharacterResponse update(Long id, CharacterCreateRequest req, Authentication auth) {
        Character c = requireManageable(id, auth);
        User me = userService.requireActive(auth);
        User assigned = resolveAssignedUser(req, me);
        // El jugador del PJ edita su ficha, pero no lo reasigna ni lo vuelve PNJ: eso lo decide
        // quien lo creó o el director de una de sus campañas.
        boolean isCreator = c.getCreatedBy() != null && c.getCreatedBy().getId().equals(me.getId());
        boolean ownsCampaign = campaignCharacters.existsInActiveCampaignOwnedBy(id, me.getEmail());
        Long currentUserId = c.getUser() != null ? c.getUser().getId() : null;
        Long nextUserId = assigned != null ? assigned.getId() : null;
        if (!isCreator && !ownsCampaign && !java.util.Objects.equals(currentUserId, nextUserId)) {
            throw new ForbiddenException(Messages.t("error.character.reassignForbidden"));
        }
        c.setUser(assigned);
        c.setIsNpc(assigned == null);
        c.setName(req.name().trim());
        c.setMaxHp(req.maxHp());
        c.setBaseInitiative(req.baseInitiative());
        applySheet(c, req);
        return toDto(characters.save(c));
    }

    @Transactional
    public void delete(Long id, Authentication auth) {
        Character c = requireManageable(id, auth);
        // La baja del personaje afecta a todas sus campañas: solo la deciden quien lo creó y su
        // jugador. El director lo quita de su campaña (DELETE /api/campaigns/{id}/characters/{cid}).
        User me = userService.requireActive(auth);
        boolean isCreator = c.getCreatedBy() != null && c.getCreatedBy().getId().equals(me.getId());
        boolean isAssigned = c.getUser() != null && c.getUser().getId().equals(me.getId());
        if (!isCreator && !isAssigned) throw new ForbiddenException(Messages.t("error.character.deleteForbidden"));
        c.setDeletedAt(Instant.now());
        characters.save(c);
    }

    @Transactional
    public void addToCampaign(Long characterId, Long campaignId, Authentication auth) {
        User me = userService.requireActive(auth);
        access.ensureMemberOfActive(campaignId, auth);
        Character ch = characters.findByIdAndDeletedAtIsNull(characterId)
                .orElseThrow(() -> new NotFoundException(Messages.t("error.character.notFound")));

        boolean isCreator = ch.getCreatedBy() != null && ch.getCreatedBy().getId().equals(me.getId());
        boolean isAssigned = ch.getUser() != null && ch.getUser().getId().equals(me.getId());
        if (!isCreator && !isAssigned) {
            throw new ForbiddenException(Messages.t("error.character.attachForbidden"));
        }
        // Los PNJ son del director: un jugador no los suma a la campaña.
        if (Boolean.TRUE.equals(ch.getIsNpc()) && !access.isOwner(campaignId, me.getEmail())) {
            throw new ForbiddenException(Messages.t("error.character.npcOwnerOnly"));
        }
        if (ch.getUser() != null && !access.isMember(campaignId, ch.getUser().getEmail())) {
            throw new BadRequestException(Messages.t("error.character.playerNotMember"));
        }

        Campaign campaign = access.requireCampaign(campaignId);
        campaignCharacters.findByCampaignIdAndCharacterId(campaignId, characterId)
                .ifPresentOrElse(existing -> {
                    // Si había sido quitado antes, se reactiva el vínculo.
                    if (existing.getDeletedAt() != null) {
                        existing.setDeletedAt(null);
                        campaignCharacters.save(existing);
                    }
                }, () -> campaignCharacters.save(CampaignCharacter.builder().campaign(campaign).character(ch)
                        // Los PNJ entran ocultos: el director decide cuándo los ven los jugadores.
                        .visibleToPlayers(!Boolean.TRUE.equals(ch.getIsNpc())).build()));
        // Un personaje nuevo (o que vuelve) cambia los monederos de la tesorería.
        events.publishEvent(TreasuryChanged.wallets(campaignId, Set.of()));
    }

    /** Guarda la imagen del personaje y devuelve la anterior (para borrarla después del commit). */
    @Transactional
    public ar.utn.tup.goblinmaster.common.images.Image setImage(Long id,
            ar.utn.tup.goblinmaster.common.images.Image image, Authentication auth) {
        Character c = requireManageable(id, auth);
        var previous = c.getImage();
        c.setImage(image);
        characters.save(c);
        return previous;
    }

    /** Verifica que el usuario pueda editar el personaje (para validar antes de subir una imagen). */
    @Transactional(readOnly = true)
    public void ensureManageable(Long id, Authentication auth) {
        requireManageable(id, auth);
    }

    // ---------- helpers ----------

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }

    private static void applySheet(Character c, CharacterCreateRequest req) {
        c.setDescription(blankToNull(req.description()));
        c.setRace(blankToNull(req.race()));
        c.setCharacterClass(blankToNull(req.characterClass()));
        c.setLevel(req.level());
        c.setAffiliation(blankToNull(req.affiliation()));
        c.setLocation(blankToNull(req.location()));
        c.setExtraInfo(blankToNull(req.extraInfo()));
    }

    /**
     * Jugador al que se asigna el personaje: uno mismo o alguien que juega en una campaña que
     * dirige quien lo crea. Cualquier otro id responde lo mismo que un id inexistente, para no
     * revelar qué usuarios existen.
     */
    private User resolveAssignedUser(CharacterCreateRequest req, User me) {
        if (Boolean.TRUE.equals(req.isNpc()) || req.userId() == null) return null;
        if (req.userId().equals(me.getId())) return me;
        if (!access.isPlayerOf(me.getId(), req.userId())) {
            throw new NotFoundException(Messages.t("error.character.playerNotFound"));
        }
        return users.findByIdAndActiveTrue(req.userId())
                .orElseThrow(() -> new NotFoundException(Messages.t("error.character.playerNotFound")));
    }

    /**
     * Devuelve el personaje si el usuario puede editarlo: quien lo creó, su jugador o el director
     * de una campaña ACTIVA donde participa. Si no, 404 (no revela su existencia).
     */
    private Character requireManageable(Long id, Authentication auth) {
        return requireAccess(id, auth, true);
    }

    /** Para leer alcanza con dirigir una campaña donde participa, aunque esté archivada. */
    private Character requireReadable(Long id, Authentication auth) {
        return requireAccess(id, auth, false);
    }

    private Character requireAccess(Long id, Authentication auth, boolean write) {
        User me = userService.requireActive(auth);
        Character c = characters.findByIdAndDeletedAtIsNull(id)
                .orElseThrow(() -> new NotFoundException(Messages.t("error.character.notFound")));
        boolean isCreator = c.getCreatedBy() != null && c.getCreatedBy().getId().equals(me.getId());
        boolean isAssigned = c.getUser() != null && c.getUser().getId().equals(me.getId());
        if (isCreator || isAssigned) return c;
        boolean ownsCampaign = write
                ? campaignCharacters.existsInActiveCampaignOwnedBy(id, me.getEmail())
                : campaignCharacters.existsActiveInCampaignOwnedBy(id, me.getEmail());
        if (!ownsCampaign) throw new NotFoundException(Messages.t("error.character.notFound"));
        return c;
    }

    private CharacterResponse toDto(Character c) {
        return new CharacterResponse(
                c.getId(),
                c.getUser() != null ? c.getUser().getId() : null,
                c.getName(),
                c.getMaxHp(),
                c.getBaseInitiative(),
                c.getIsNpc(),
                imageUrls.url(c.getImage()),
                c.getDescription(),
                c.getRace(),
                c.getCharacterClass(),
                c.getLevel(),
                c.getAffiliation(),
                c.getLocation(),
                c.getExtraInfo()
        );
    }
}
