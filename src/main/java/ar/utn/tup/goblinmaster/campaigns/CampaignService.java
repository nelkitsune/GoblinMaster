package ar.utn.tup.goblinmaster.campaigns;

import ar.utn.tup.goblinmaster.common.exception.BadRequestException;
import ar.utn.tup.goblinmaster.common.i18n.Messages;
import ar.utn.tup.goblinmaster.campaigns.CampaignMember.CampaignRole;
import ar.utn.tup.goblinmaster.campaigns.dto.*;
import ar.utn.tup.goblinmaster.common.exception.ConflictException;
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
import java.security.SecureRandom;
import java.time.Instant;
import java.util.List;
import java.util.Locale;

@Service
public class CampaignService {

    private static final String JOIN_CODE_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
    private static final SecureRandom RANDOM = new SecureRandom();

    private final CampaignRepository campaigns;
    private final CampaignMemberRepository members;
    private final CampaignCharacterRepository campaignCharacters;
    private final UserRepository users;
    private final UserService userService;
    private final CampaignAccessService access;
    private final ApplicationEventPublisher events;
    private final ar.utn.tup.goblinmaster.common.images.ImageUrls imageUrls;

    public CampaignService(CampaignRepository campaigns, CampaignMemberRepository members,
                           CampaignCharacterRepository campaignCharacters, UserRepository users,
                           UserService userService, CampaignAccessService access, ApplicationEventPublisher events,
                           ar.utn.tup.goblinmaster.common.images.ImageUrls imageUrls) {
        this.campaigns = campaigns;
        this.members = members;
        this.campaignCharacters = campaignCharacters;
        this.users = users;
        this.userService = userService;
        this.access = access;
        this.events = events;
        this.imageUrls = imageUrls;
    }

    // ---------- Campañas ----------

    @Transactional
    public CampaignResponse create(CreateCampaignRequest req, Authentication auth) {
        User owner = userService.requireActive(auth);
        Campaign c = Campaign.builder()
                .name(req.name().trim())
                .description(req.description())
                .owner(owner)
                .active(true)
                .system(req.game_system())
                .setting(req.setting())
                .joinCode(generateJoinCode())
                .build();
        Campaign saved = campaigns.save(c);
        members.save(CampaignMember.builder().campaign(saved).user(owner).role(CampaignRole.OWNER).build());
        return toDto(saved, 1, null, owner.getId());
    }

    @Transactional(readOnly = true)
    public CampaignResponse getOne(Long id, Authentication auth) {
        access.ensureMember(id, auth);
        Campaign c = access.requireCampaign(id);
        return toDto(c, members.countByCampaignId(id), null, userService.requireActive(auth).getId());
    }

    @Transactional(readOnly = true)
    public List<CampaignResponse> listUserCampaignsFiltered(String status, String name, Authentication auth) {
        User user = userService.requireActive(auth);
        Boolean active = switch (status == null || status.isBlank() ? "all" : status.toLowerCase(Locale.ROOT)) {
            case "active" -> true;
            case "archived" -> false;
            case "all" -> null;
            default -> throw new BadRequestException(Messages.t("error.campaign.invalidStatus"));
        };
        String nameFilter = (name == null || name.isBlank()) ? null : name.trim();
        return campaigns.findUserCampaignsWithFilters(user.getId(), active, nameFilter).stream()
                .map(row -> toDto(row.getCampaign(), row.getMembersCount(), null, user.getId()))
                .toList();
    }

    public static final int RECENT_DEFAULT = 4;
    public static final int RECENT_MAX = 20;

    /**
     * Registra que el usuario abrió la campaña. Vale también para archivadas: es un dato personal
     * del miembro, no modifica la campaña.
     */
    @Transactional
    public void markOpened(Long id, Authentication auth) {
        access.ensureMember(id, auth);
        User user = userService.requireActive(auth);
        members.touchLastOpened(id, user.getId(), Instant.now());
    }

    /** Últimas campañas que abrió el usuario (acceso rápido del dashboard). */
    @Transactional(readOnly = true)
    public List<CampaignResponse> listRecent(Integer limit, Authentication auth) {
        int size = limit == null ? RECENT_DEFAULT : limit;
        if (size < 1 || size > RECENT_MAX) {
            throw new BadRequestException(Messages.t("error.campaign.invalidLimit", RECENT_MAX));
        }
        User user = userService.requireActive(auth);
        return campaigns.findRecentForUser(user.getId(), org.springframework.data.domain.PageRequest.of(0, size)).stream()
                .map(row -> toDto(row.getCampaign(), row.getMembersCount(), row.getLastOpenedAt(), user.getId()))
                .toList();
    }

    @Transactional
    public CampaignResponse update(Long id, UpdateCampaignRequest req, Authentication auth) {
        access.ensureOwner(id, auth);
        Campaign c = access.requireCampaign(id);
        // Archivada es de solo lectura; lo único permitido es reactivarla (y editarla a la vez).
        if (!Boolean.TRUE.equals(c.getActive()) && !Boolean.TRUE.equals(req.active())) {
            throw new ConflictException(Messages.t("error.campaign.archived"));
        }

        if (req.name() != null && !req.name().isBlank()) c.setName(req.name().trim());
        if (req.description() != null) c.setDescription(req.description());
        if (req.game_system() != null) c.setSystem(req.game_system());
        if (req.setting() != null) c.setSetting(req.setting());
        if (req.active() != null) {
            c.setActive(req.active());
            c.setDeletedAt(req.active() ? null : (c.getDeletedAt() != null ? c.getDeletedAt() : Instant.now()));
            // La tesorería pasa a solo lectura (o vuelve a operar): que la vean al día.
            events.publishEvent(TreasuryChanged.wallets(id, Set.of()));
        }
        Campaign saved = campaigns.save(c);
        return toDto(saved, members.countByCampaignId(id), null, saved.getOwner().getId());
    }

    /** Archiva la campaña (borrado lógico): los datos se conservan. */
    @Transactional
    public void softDelete(Long id, Authentication auth) {
        access.ensureOwner(id, auth);
        Campaign c = access.requireCampaign(id);
        if (Boolean.FALSE.equals(c.getActive()) && c.getDeletedAt() != null) return;
        c.setActive(false);
        c.setDeletedAt(Instant.now());
        campaigns.save(c);
        events.publishEvent(TreasuryChanged.wallets(id, Set.of()));
    }

    // ---------- Miembros ----------

    @Transactional(readOnly = true)
    public List<MemberResponse> listMembers(Long campaignId, Authentication auth) {
        access.ensureMember(campaignId, auth);
        String me = auth.getName();
        // Cada uno ve solo su propio email: los demás jugadores no lo necesitan.
        return members.findAllByCampaignId(campaignId).stream()
                .map(m -> new MemberResponse(
                        m.getId(),
                        m.getUser().getId(),
                        m.getUser().getUsername(),
                        m.getUser().getEmail().equalsIgnoreCase(me) ? m.getUser().getEmail() : null,
                        m.getRole().name(),
                        m.getJoinedAt()))
                .toList();
    }

    @Transactional
    public void addMember(Long campaignId, AddMemberRequest req, Authentication auth) {
        access.ensureOwnerOfActive(campaignId, auth);
        Campaign c = access.requireCampaign(campaignId);
        User u = users.findByUserCodeAndActiveTrue(req.userCode().trim().toUpperCase(Locale.ROOT))
                .orElseThrow(() -> new NotFoundException(Messages.t("error.user.notFound")));
        if (members.existsByCampaignIdAndUserId(campaignId, u.getId())) {
            throw new ConflictException(Messages.t("error.campaign.alreadyMember"));
        }
        members.save(CampaignMember.builder().campaign(c).user(u).role(CampaignRole.PLAYER).build());
    }

    /** El jugador deja la campaña por su cuenta. El director primero tiene que cederla. */
    @Transactional
    public void leave(Long campaignId, Authentication auth) {
        access.ensureMember(campaignId, auth);
        User me = userService.requireActive(auth);
        if (access.isOwner(campaignId, me.getEmail())) {
            throw new BadRequestException(Messages.t("error.campaign.ownerCantLeave"));
        }
        members.deleteByCampaignIdAndUserId(campaignId, me.getId());
        // Su stream de la tesorería se cierra con el próximo evento: que sea ahora.
        events.publishEvent(TreasuryChanged.wallets(campaignId, Set.of()));
    }

    /** Código de invitación nuevo: el anterior deja de funcionar (por ejemplo, si se filtró). */
    @Transactional
    public CampaignResponse regenerateJoinCode(Long campaignId, Authentication auth) {
        access.ensureOwnerOfActive(campaignId, auth);
        Campaign c = access.requireCampaign(campaignId);
        c.setJoinCode(generateJoinCode());
        Campaign saved = campaigns.save(c);
        return toDto(saved, members.countByCampaignId(campaignId), null, saved.getOwner().getId());
    }

    @Transactional
    public void removeMember(Long campaignId, Long userId, Authentication auth) {
        access.ensureOwnerOfActive(campaignId, auth);
        CampaignMember target = members.findAllByCampaignId(campaignId).stream()
                .filter(m -> m.getUser().getId().equals(userId))
                .findFirst()
                .orElseThrow(() -> new NotFoundException(Messages.t("error.campaign.userNotMember")));
        if (target.getRole() == CampaignRole.OWNER) {
            throw new BadRequestException(Messages.t("error.campaign.removeOwner"));
        }
        members.deleteByCampaignIdAndUserId(campaignId, userId);
        events.publishEvent(TreasuryChanged.wallets(campaignId, Set.of()));
    }

    /**
     * Cede la campaña a otro miembro. El dueño actual pasa a ser jugador.
     * También actualiza campaigns.owner_id para mantener ambas fuentes coherentes.
     */
    @Transactional
    public void transferOwnership(Long campaignId, Long toUserId, Authentication auth) {
        // Como el resto de las escrituras: una campaña archivada es de solo lectura.
        access.ensureOwnerOfActive(campaignId, auth);
        User current = userService.requireActive(auth);
        if (current.getId().equals(toUserId)) {
            throw new BadRequestException(Messages.t("error.campaign.alreadyOwner"));
        }
        Campaign c = access.requireCampaign(campaignId);
        List<CampaignMember> all = members.findAllByCampaignId(campaignId);
        CampaignMember target = all.stream()
                .filter(m -> m.getUser().getId().equals(toUserId))
                .findFirst()
                .orElseThrow(() -> new NotFoundException(Messages.t("error.campaign.newOwnerNotMember")));

        // Primero se degrada al dueño actual y se sincroniza: el índice uq_cm_single_owner
        // no admite dos OWNER en la misma campaña, ni siquiera de forma transitoria.
        all.stream()
                .filter(m -> m.getRole() == CampaignRole.OWNER)
                .forEach(m -> m.setRole(CampaignRole.PLAYER));
        members.saveAllAndFlush(all);

        target.setRole(CampaignRole.OWNER);
        members.saveAndFlush(target);
        c.setOwner(target.getUser());
        campaigns.save(c);
    }

    @Transactional
    public CampaignResponse joinByCode(String code, Authentication auth) {
        User user = userService.requireActive(auth);
        String normalized = code.trim().toUpperCase(Locale.ROOT);
        Campaign campaign = campaigns.findByJoinCode(normalized);
        if (campaign == null || !Boolean.TRUE.equals(campaign.getActive())) {
            throw new NotFoundException(Messages.t("error.campaign.codeNotFound"));
        }
        if (members.existsByCampaignIdAndUserId(campaign.getId(), user.getId())) {
            throw new ConflictException(Messages.t("error.campaign.alreadyJoined"));
        }
        members.save(CampaignMember.builder().campaign(campaign).user(user).role(CampaignRole.PLAYER).build());
        return toDto(campaign, members.countByCampaignId(campaign.getId()), null, user.getId());
    }

    // ---------- Personajes de la campaña ----------

    @Transactional(readOnly = true)
    public List<CampaignCharacterResponse> listCampaignCharacters(Long campaignId, Authentication auth) {
        access.ensureMember(campaignId, auth);
        // Los jugadores ven los PJ y solo los PNJ que el director marcó visibles.
        boolean dm = access.isOwner(campaignId, auth.getName());
        return campaignCharacters.findAllByCampaignId(campaignId).stream()
                .filter(cc -> cc.getDeletedAt() == null)
                .filter(cc -> dm || !Boolean.TRUE.equals(cc.getCharacter().getIsNpc()) || cc.isVisibleToPlayers())
                .map(cc -> {
                    var ch = cc.getCharacter();
                    return new CampaignCharacterResponse(
                            cc.getId(),
                            campaignId,
                            ch.getId(),
                            ch.getName(),
                            Boolean.TRUE.equals(ch.getIsNpc()),
                            ch.getDeletedAt(),
                            ch.getDeletedAt() != null,
                            ch.getUser() != null ? ch.getUser().getId() : null,
                            ch.getUser() != null ? ch.getUser().getUsername() : null,
                            imageUrls.url(ch.getImage()),
                            ch.getRace(),
                            ch.getCharacterClass(),
                            ch.getLevel(),
                            cc.isVisibleToPlayers());
                })
                .toList();
    }

    @Transactional
    public void removeCharacterFromCampaign(Long campaignId, Long characterId, Authentication auth) {
        access.ensureOwnerOfActive(campaignId, auth);
        CampaignCharacter cc = campaignCharacters.findByCampaignIdAndCharacterId(campaignId, characterId)
                .orElseThrow(() -> new NotFoundException(Messages.t("error.campaign.characterNotInCampaign")));
        cc.setDeletedAt(Instant.now());
        campaignCharacters.save(cc);
        // Su monedero queda congelado.
        events.publishEvent(TreasuryChanged.wallets(campaignId, Set.of()));
    }

    // ---------- Imagen ----------

    /**
     * Pone la portada (ya subida al servicio de imágenes) y devuelve la anterior, o null. Solo el
     * director y con la campaña activa: se vuelve a verificar acá, en la misma transacción.
     */
    @Transactional
    public ar.utn.tup.goblinmaster.common.images.Image setImage(Long campaignId,
            ar.utn.tup.goblinmaster.common.images.Image image, Authentication auth) {
        access.ensureOwnerOfActive(campaignId, auth);
        Campaign c = access.requireCampaign(campaignId);
        var previous = c.getImage();
        c.setImage(image);
        campaigns.save(c);
        return previous;
    }

    // ---------- helpers ----------

    private String generateJoinCode() {
        for (int attempt = 0; attempt < 10; attempt++) {
            StringBuilder sb = new StringBuilder("GM-");
            for (int i = 0; i < 8; i++) sb.append(JOIN_CODE_ALPHABET.charAt(RANDOM.nextInt(JOIN_CODE_ALPHABET.length())));
            String code = sb.toString();
            if (!campaigns.existsByJoinCode(code)) return code;
        }
        throw new IllegalStateException(Messages.t("error.campaign.codeGeneration"));
    }

    /**
     * {@code viewerId}: quien pide. El código de invitación solo se le manda al director: un
     * jugador no tiene por qué poder invitar a otros (la interfaz tampoco se lo muestra).
     */
    private CampaignResponse toDto(Campaign c, long membersCount, Instant lastOpenedAt, Long viewerId) {
        boolean owner = c.getOwner() != null && c.getOwner().getId().equals(viewerId);
        return new CampaignResponse(
                c.getId(),
                c.getName(),
                c.getDescription(),
                Boolean.TRUE.equals(c.getActive()),
                c.getOwner().getId(),
                c.getSystem(),
                c.getSetting(),
                imageUrls.url(c.getImage()),
                owner ? c.getJoinCode() : null,
                c.getCreatedAt(),
                c.getUpdatedAt(),
                c.getDeletedAt(),
                membersCount,
                lastOpenedAt
        );
    }
}
