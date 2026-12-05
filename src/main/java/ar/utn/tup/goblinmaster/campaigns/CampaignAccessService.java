package ar.utn.tup.goblinmaster.campaigns;

import ar.utn.tup.goblinmaster.common.i18n.Messages;
import ar.utn.tup.goblinmaster.campaigns.CampaignMember.CampaignRole;
import ar.utn.tup.goblinmaster.common.exception.ConflictException;
import ar.utn.tup.goblinmaster.common.exception.ForbiddenException;
import ar.utn.tup.goblinmaster.common.exception.NotFoundException;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Reglas de acceso a una campaña, compartidas por todos los módulos
 * (campañas, personajes, homebrew, registro de XP, imágenes).
 *
 * - Miembro: cualquier participante (OWNER o PLAYER).
 * - Dueño: el miembro con rol OWNER (quien dirige la partida).
 */
@Service
@Transactional(readOnly = true)
public class CampaignAccessService {

    private final CampaignRepository campaigns;
    private final CampaignMemberRepository members;

    public CampaignAccessService(CampaignRepository campaigns, CampaignMemberRepository members) {
        this.campaigns = campaigns;
        this.members = members;
    }

    public Campaign requireCampaign(Long campaignId) {
        return campaigns.findById(campaignId)
                .orElseThrow(() -> new NotFoundException(Messages.t("error.campaign.notFound")));
    }

    public boolean isMember(Long campaignId, String email) {
        return email != null && members.findByCampaignIdAndUserEmail(campaignId, email).isPresent();
    }

    public boolean isOwner(Long campaignId, String email) {
        return email != null && members.existsByCampaignIdAndUserEmailAndRole(campaignId, email, CampaignRole.OWNER);
    }

    /** true si el jugador participa de alguna campaña que dirige {@code ownerId}. */
    public boolean isPlayerOf(Long ownerId, Long playerId) {
        return ownerId != null && playerId != null
                && members.existsPlayerInCampaignsOf(ownerId, playerId, CampaignRole.OWNER);
    }

    /** Lanza 404 si la campaña no existe y 403 si el usuario no participa. */
    public void ensureMember(Long campaignId, Authentication auth) {
        requireCampaign(campaignId);
        if (!isMember(campaignId, nameOf(auth))) {
            throw new ForbiddenException(Messages.t("error.campaign.notMember"));
        }
    }

    /** Lanza 404 si la campaña no existe y 403 si el usuario no es el dueño. */
    public void ensureOwner(Long campaignId, Authentication auth) {
        requireCampaign(campaignId);
        if (!isOwner(campaignId, nameOf(auth))) {
            throw new ForbiddenException(Messages.t("error.campaign.ownerOnly"));
        }
    }

    /**
     * Como {@link #ensureOwner}, y además exige que la campaña esté activa: una campaña archivada
     * es de solo lectura (409) hasta que su director la reactive.
     */
    public void ensureOwnerOfActive(Long campaignId, Authentication auth) {
        ensureOwner(campaignId, auth);
        ensureActive(campaignId);
    }

    /** Como {@link #ensureMember}, y además exige que la campaña esté activa. */
    public void ensureMemberOfActive(Long campaignId, Authentication auth) {
        ensureMember(campaignId, auth);
        ensureActive(campaignId);
    }

    public void ensureActive(Long campaignId) {
        if (!Boolean.TRUE.equals(requireCampaign(campaignId).getActive())) {
            throw new ConflictException(Messages.t("error.campaign.archived"));
        }
    }

    private static String nameOf(Authentication auth) {
        return auth == null ? null : auth.getName();
    }
}
