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
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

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

    public CharacterService(CharacterRepository characters, UserRepository users, UserService userService,
                            CampaignAccessService access, CampaignCharacterRepository campaignCharacters) {
        this.characters = characters;
        this.users = users;
        this.userService = userService;
        this.access = access;
        this.campaignCharacters = campaignCharacters;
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
        return toDto(characters.save(c));
    }

    @Transactional(readOnly = true)
    public List<CharacterResponse> list(Authentication auth) {
        User me = userService.requireActive(auth);
        return characters.findVisibleForUser(me.getId()).stream().map(this::toDto).toList();
    }

    @Transactional(readOnly = true)
    public CharacterResponse get(Long id, Authentication auth) {
        Character c = requireManageable(id, auth);
        return toDto(c);
    }

    @Transactional
    public CharacterResponse update(Long id, CharacterCreateRequest req, Authentication auth) {
        Character c = requireManageable(id, auth);
        User assigned = resolveAssignedUser(req, userService.requireActive(auth));
        c.setUser(assigned);
        c.setIsNpc(assigned == null);
        c.setName(req.name().trim());
        c.setMaxHp(req.maxHp());
        c.setBaseInitiative(req.baseInitiative());
        return toDto(characters.save(c));
    }

    @Transactional
    public void delete(Long id, Authentication auth) {
        Character c = requireManageable(id, auth);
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
                }, () -> campaignCharacters.save(
                        CampaignCharacter.builder().campaign(campaign).character(ch).build()));
    }

    // ---------- helpers ----------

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

    /** Devuelve el personaje si el usuario puede administrarlo; si no, 404 (no revela su existencia). */
    private Character requireManageable(Long id, Authentication auth) {
        User me = userService.requireActive(auth);
        Character c = characters.findByIdAndDeletedAtIsNull(id)
                .orElseThrow(() -> new NotFoundException(Messages.t("error.character.notFound")));
        boolean isCreator = c.getCreatedBy() != null && c.getCreatedBy().getId().equals(me.getId());
        boolean isAssigned = c.getUser() != null && c.getUser().getId().equals(me.getId());
        boolean ownsCampaign = campaignCharacters.existsActiveInCampaignOwnedBy(id, me.getEmail());
        if (!isCreator && !isAssigned && !ownsCampaign) {
            throw new NotFoundException(Messages.t("error.character.notFound"));
        }
        return c;
    }

    private CharacterResponse toDto(Character c) {
        return new CharacterResponse(
                c.getId(),
                c.getUser() != null ? c.getUser().getId() : null,
                c.getName(),
                c.getMaxHp(),
                c.getBaseInitiative(),
                c.getIsNpc()
        );
    }
}
