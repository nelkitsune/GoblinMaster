package ar.utn.tup.goblinmaster.treasury;

import ar.utn.tup.goblinmaster.common.exception.BadRequestException;
import ar.utn.tup.goblinmaster.common.exception.ForbiddenException;
import ar.utn.tup.goblinmaster.common.exception.NotFoundException;
import ar.utn.tup.goblinmaster.common.i18n.Messages;
import ar.utn.tup.goblinmaster.treasury.TreasuryAccess.Ctx;
import ar.utn.tup.goblinmaster.treasury.dto.*;
import ar.utn.tup.goblinmaster.treasury.money.Coins;
import ar.utn.tup.goblinmaster.treasury.stream.TreasuryChanged;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Set;

/** Resumen de la tesorería, monederos, fondos compartidos y configuración. */
@Service
public class TreasuryService {

    private final TreasuryAccess access;
    private final WalletRepository wallets;
    private final TreasurySettingsRepository settings;
    private final TreasuryMapper mapper;
    private final ApplicationEventPublisher events;

    public TreasuryService(TreasuryAccess access, WalletRepository wallets, TreasurySettingsRepository settings,
                           TreasuryMapper mapper, ApplicationEventPublisher events) {
        this.access = access;
        this.wallets = wallets;
        this.settings = settings;
        this.mapper = mapper;
        this.events = events;
    }

    boolean playersCanTransfer(Long campaignId) {
        return settings.findById(campaignId).map(TreasurySettings::isPlayersCanTransfer).orElse(false);
    }

    // ---------------------------------------------------------------- lectura

    @Transactional(readOnly = true)
    public TreasurySummaryResponse summary(Long campaignId, Authentication auth) {
        Ctx ctx = access.resolve(campaignId, auth);
        boolean canTransfer = playersCanTransfer(campaignId);
        List<WalletResponse> characters = new ArrayList<>();
        List<WalletResponse> entities = new ArrayList<>();
        List<TransferTargetResponse> targets = new ArrayList<>();
        Coins total = Coins.ZERO;

        for (Wallet w : wallets.findByCampaign(campaignId)) {
            if (!access.isListed(ctx, w)) {
                continue;
            }
            WalletResponse dto = mapper.wallet(ctx, w);
            (w.getKind() == WalletKind.CHARACTER ? characters : entities).add(dto);
            if (dto.balance() != null && !dto.frozen()) {
                total = total.plus(w.balance());
            }
            if (isTransferTarget(ctx, w, canTransfer)) {
                targets.add(new TransferTargetResponse(w.getId(), w.getKind(), access.label(ctx, w), dto.mine()));
            }
        }
        Comparator<WalletResponse> byName = Comparator
                .comparing((WalletResponse r) -> r.frozen())
                .thenComparing(r -> !r.mine())
                .thenComparing(r -> r.npc())
                .thenComparing(r -> String.valueOf(r.kind() == WalletKind.ENTITY ? r.name() : r.characterName()),
                        String.CASE_INSENSITIVE_ORDER);
        characters.sort(byName);
        entities.sort(byName);
        return new TreasurySummaryResponse(campaignId, ctx.dm(), !ctx.active(), new SettingsResponse(canTransfer),
                characters, entities, targets, CoinsResponse.of(total));
    }

    /** Monederos a los que quien pide puede mandar dinero (el backend lo vuelve a validar al operar). */
    private boolean isTransferTarget(Ctx ctx, Wallet w, boolean playersCanTransfer) {
        if (!ctx.active() || TreasuryAccess.frozen(w)) {
            return false;
        }
        if (ctx.dm()) {
            return true;
        }
        if (w.getKind() == WalletKind.ENTITY) {
            return w.isPlayersCanDeposit() && access.isListed(ctx, w);
        }
        return access.mine(ctx, w) || playersCanTransfer && !TreasuryAccess.hiddenNpc(w);
    }

    @Transactional(readOnly = true)
    public WalletResponse wallet(Long campaignId, Long walletId, Authentication auth) {
        Ctx ctx = access.resolve(campaignId, auth);
        Wallet w = requireVisible(ctx, walletId);
        return mapper.wallet(ctx, w);
    }

    private Wallet requireVisible(Ctx ctx, Long walletId) {
        return wallets.findInCampaign(walletId, ctx.campaignId())
                .filter(w -> access.canSeeBalance(ctx, w))
                .orElseThrow(() -> new NotFoundException(Messages.t("error.treasury.walletNotFound")));
    }

    // ---------------------------------------------------------------- escritura

    @Transactional
    public SettingsResponse updateSettings(Long campaignId, SettingsRequest req, Authentication auth) {
        Ctx ctx = access.resolve(campaignId, auth);
        access.requireDm(ctx);
        access.requireActive(ctx);
        TreasurySettings s = settings.findById(campaignId).orElseGet(() -> new TreasurySettings(campaignId));
        s.setPlayersCanTransfer(req.playersCanTransfer());
        settings.save(s);
        events.publishEvent(TreasuryChanged.settings(campaignId));
        return new SettingsResponse(s.isPlayersCanTransfer());
    }

    /** El jugador decide sobre el monedero de su PJ; el director, sobre cualquiera. */
    @Transactional
    public WalletResponse updateVisibility(Long campaignId, Long walletId, VisibilityRequest req, Authentication auth) {
        Ctx ctx = access.resolve(campaignId, auth);
        access.requireActive(ctx);
        Wallet w = requireVisible(ctx, walletId);
        if (!access.canEditVisibility(ctx, w)) {
            throw new ForbiddenException(Messages.t("error.treasury.notAllowed"));
        }
        w.setVisibility(req.visibility());
        return changed(ctx, w);
    }

    @Transactional
    public WalletResponse createEntity(Long campaignId, EntityWalletRequest req, Authentication auth) {
        Ctx ctx = access.resolve(campaignId, auth);
        access.requireDm(ctx);
        access.requireActive(ctx);
        Wallet w = Wallet.entity(campaignId, req.name().strip(), blankToNull(req.description()),
                req.visibility() == null ? WalletVisibility.PRIVATE : req.visibility(),
                Boolean.TRUE.equals(req.playersCanDeposit()), Boolean.TRUE.equals(req.playersCanWithdraw()));
        return changed(ctx, wallets.save(w));
    }

    @Transactional
    public WalletResponse updateEntity(Long campaignId, Long walletId, EntityWalletRequest req, Authentication auth) {
        Ctx ctx = access.resolve(campaignId, auth);
        access.requireDm(ctx);
        access.requireActive(ctx);
        Wallet w = requireEntity(ctx, walletId);
        w.setName(req.name().strip());
        w.setDescription(blankToNull(req.description()));
        if (req.visibility() != null) {
            w.setVisibility(req.visibility());
        }
        if (req.playersCanDeposit() != null) {
            w.setPlayersCanDeposit(req.playersCanDeposit());
        }
        if (req.playersCanWithdraw() != null) {
            w.setPlayersCanWithdraw(req.playersCanWithdraw());
        }
        return changed(ctx, w);
    }

    /** Un fondo archivado conserva su saldo y su historial; queda de solo lectura hasta restaurarlo. */
    @Transactional
    public WalletResponse setEntityActive(Long campaignId, Long walletId, boolean active, Authentication auth) {
        Ctx ctx = access.resolve(campaignId, auth);
        access.requireDm(ctx);
        access.requireActive(ctx);
        Wallet w = requireEntity(ctx, walletId);
        w.setActive(active);
        return changed(ctx, w);
    }

    /** Avisa por SSE (después del commit) y devuelve el monedero. */
    private WalletResponse changed(Ctx ctx, Wallet w) {
        events.publishEvent(TreasuryChanged.wallets(ctx.campaignId(), Set.of(w.getId())));
        return mapper.wallet(ctx, w);
    }

    private Wallet requireEntity(Ctx ctx, Long walletId) {
        Wallet w = requireVisible(ctx, walletId);
        if (w.getKind() != WalletKind.ENTITY) {
            throw new BadRequestException(Messages.t("error.treasury.notEntity"));
        }
        return w;
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.strip();
    }
}
