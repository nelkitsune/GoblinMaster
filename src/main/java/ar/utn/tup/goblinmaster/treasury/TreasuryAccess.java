package ar.utn.tup.goblinmaster.treasury;

import ar.utn.tup.goblinmaster.campaigns.Campaign;
import ar.utn.tup.goblinmaster.campaigns.CampaignAccessService;
import ar.utn.tup.goblinmaster.campaigns.CampaignCharacter;
import ar.utn.tup.goblinmaster.characters.Character;
import ar.utn.tup.goblinmaster.common.exception.ConflictException;
import ar.utn.tup.goblinmaster.common.exception.ForbiddenException;
import ar.utn.tup.goblinmaster.common.i18n.Messages;
import ar.utn.tup.goblinmaster.users.User;
import ar.utn.tup.goblinmaster.users.UserService;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Component;

/**
 * Todas las reglas de quién ve y quién opera cada monedero. Se resuelven acá, en el backend;
 * los flags que recibe el front son solo para mostrar u ocultar botones.
 *
 * <ul>
 *   <li>Congelado: monedero de un personaje que ya no está en la campaña (o fue dado de baja),
 *       o fondo archivado. El director lo ve; nadie opera sobre él.</li>
 *   <li>Propio: monedero del PJ asignado a quien pide. Un PNJ no es de nadie.</li>
 *   <li>Saldo: el director, siempre. El jugador: el propio, los de personajes en PARTY (salvo
 *       PNJ ocultos) y los fondos PARTY activos.</li>
 *   <li>Historial: el director, siempre. El jugador: el de sus monederos y el de los fondos
 *       PARTY. El saldo de otro jugador en PARTY no incluye su historial.</li>
 * </ul>
 */
@Component
public class TreasuryAccess {

    private final CampaignAccessService access;
    private final UserService userService;

    public TreasuryAccess(CampaignAccessService access, UserService userService) {
        this.access = access;
        this.userService = userService;
    }

    /** Quién pide y desde qué campaña. */
    public record Ctx(User me, Campaign campaign, boolean dm) {
        public boolean active() {
            return Boolean.TRUE.equals(campaign.getActive());
        }

        public Long campaignId() {
            return campaign.getId();
        }
    }

    /** No carga ningún monedero: así el bloqueo de MovementService es la primera lectura. */
    public Ctx resolve(Long campaignId, Authentication auth) {
        User me = userService.requireActive(auth);
        access.ensureMember(campaignId, auth);
        Campaign campaign = access.requireCampaign(campaignId);
        return new Ctx(me, campaign, access.isOwner(campaignId, me.getEmail()));
    }

    public void requireDm(Ctx ctx) {
        if (!ctx.dm()) {
            throw new ForbiddenException(Messages.t("error.treasury.dmOnly"));
        }
    }

    public void requireActive(Ctx ctx) {
        if (!ctx.active()) {
            throw new ConflictException(Messages.t("error.campaign.archived"));
        }
    }

    // ----------------------------------------------------------- estado del monedero

    public static Character characterOf(Wallet w) {
        CampaignCharacter link = w.getCampaignCharacter();
        return link == null ? null : link.getCharacter();
    }

    public static boolean frozen(Wallet w) {
        if (w.getKind() == WalletKind.ENTITY) {
            return !w.isActive();
        }
        CampaignCharacter link = w.getCampaignCharacter();
        return link.getDeletedAt() != null || link.getCharacter().getDeletedAt() != null;
    }

    public static boolean npc(Wallet w) {
        Character ch = characterOf(w);
        return ch != null && (Boolean.TRUE.equals(ch.getIsNpc()) || ch.getUser() == null);
    }

    /** PNJ que el director no mostró a los jugadores. */
    public static boolean hiddenNpc(Wallet w) {
        return npc(w) && !w.getCampaignCharacter().isVisibleToPlayers();
    }

    public boolean mine(Ctx ctx, Wallet w) {
        Character ch = characterOf(w);
        return ch != null && !npc(w) && ch.getUser().getId().equals(ctx.me().getId());
    }

    // ----------------------------------------------------------- visibilidad

    public boolean canSeeBalance(Ctx ctx, Wallet w) {
        if (ctx.dm() || mine(ctx, w)) {
            return true;
        }
        if (frozen(w) || w.getVisibility() != WalletVisibility.PARTY) {
            return false;
        }
        return w.getKind() == WalletKind.ENTITY || !hiddenNpc(w);
    }

    /** Si aparece en el resumen (con o sin saldo). */
    public boolean isListed(Ctx ctx, Wallet w) {
        if (ctx.dm() || mine(ctx, w)) {
            return true;
        }
        if (frozen(w)) {
            return false;
        }
        if (w.getKind() == WalletKind.ENTITY) {
            return w.getVisibility() == WalletVisibility.PARTY;
        }
        return !hiddenNpc(w);
    }

    public boolean canSeeHistory(Ctx ctx, Wallet w) {
        if (ctx.dm() || mine(ctx, w)) {
            return true;
        }
        return w.getKind() == WalletKind.ENTITY && w.isActive() && w.getVisibility() == WalletVisibility.PARTY;
    }

    /** Nombre para mostrar, o null si quien pide no puede saber de quién es (PNJ oculto). */
    public String label(Ctx ctx, Wallet w) {
        if (w.getKind() == WalletKind.ENTITY) {
            return ctx.dm() || isListed(ctx, w) ? w.getName() : null;
        }
        return !ctx.dm() && hiddenNpc(w) ? null : characterOf(w).getName();
    }

    // ----------------------------------------------------------- acciones (para los flags del front)

    /** Ingresar, retirar y cambiar monedas. */
    public boolean canOperate(Ctx ctx, Wallet w) {
        return ctx.active() && !frozen(w) && (ctx.dm() || mine(ctx, w));
    }

    public boolean canTransferOut(Ctx ctx, Wallet w) {
        if (!ctx.active() || frozen(w)) {
            return false;
        }
        if (ctx.dm()) {
            return true;
        }
        if (mine(ctx, w)) {
            return true; // al menos hacia los fondos que aceptan depósitos; el resto se valida al operar
        }
        return w.getKind() == WalletKind.ENTITY && w.isPlayersCanWithdraw() && isListed(ctx, w);
    }

    public boolean canEditVisibility(Ctx ctx, Wallet w) {
        return ctx.active() && (ctx.dm() || mine(ctx, w));
    }
}
