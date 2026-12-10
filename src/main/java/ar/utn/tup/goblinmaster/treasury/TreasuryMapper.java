package ar.utn.tup.goblinmaster.treasury;

import ar.utn.tup.goblinmaster.characters.Character;
import ar.utn.tup.goblinmaster.treasury.TreasuryAccess.Ctx;
import ar.utn.tup.goblinmaster.treasury.dto.*;
import ar.utn.tup.goblinmaster.users.User;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.List;
import java.util.Map;

/** Arma las respuestas de la tesorería aplicando las reglas de visibilidad de {@link TreasuryAccess}. */
@Component
class TreasuryMapper {

    private final TreasuryAccess access;

    TreasuryMapper(TreasuryAccess access) {
        this.access = access;
    }

    WalletResponse wallet(Ctx ctx, Wallet w) {
        Character ch = TreasuryAccess.characterOf(w);
        boolean entity = w.getKind() == WalletKind.ENTITY;
        boolean frozen = TreasuryAccess.frozen(w);
        boolean usable = ctx.active() && !frozen;
        User player = ch == null ? null : ch.getUser();
        return new WalletResponse(
                w.getId(),
                w.getKind(),
                ch == null ? null : ch.getId(),
                ch == null ? null : access.label(ctx, w),
                TreasuryAccess.npc(w),
                player != null && player.isActive() ? player.getUsername() : null,
                w.getName(),
                w.getDescription(),
                w.getVisibility(),
                w.isPlayersCanDeposit(),
                w.isPlayersCanWithdraw(),
                access.canSeeBalance(ctx, w) ? CoinsResponse.of(w.balance()) : null,
                access.mine(ctx, w),
                frozen,
                w.isActive(),
                w.getVersion(),
                w.getUpdatedAt(),
                access.canOperate(ctx, w),
                access.canTransferOut(ctx, w),
                usable && entity && (ctx.dm() || w.isPlayersCanDeposit() && access.isListed(ctx, w)),
                usable && entity && (ctx.dm() || w.isPlayersCanWithdraw() && access.isListed(ctx, w)),
                access.canEditVisibility(ctx, w),
                ctx.dm() && ctx.active() && entity,
                access.canSeeHistory(ctx, w));
    }

    WalletRefResponse ref(Ctx ctx, Long walletId, Map<Long, Wallet> wallets) {
        if (walletId == null) {
            return null;
        }
        Wallet w = wallets.get(walletId);
        String label = access.label(ctx, w);
        return label == null
                ? new WalletRefResponse(null, w.getKind(), null, true)
                : new WalletRefResponse(w.getId(), w.getKind(), label, false);
    }

    /**
     * {@code revealedAt}: cuándo se reveló, si estaba oculto. Los jugadores nunca reciben un
     * movimiento oculto sin revelar (lo filtra la consulta); el director lo ve con {@code concealed}
     * y con los datos del robo.
     */
    MovementResponse movement(Ctx ctx, WalletMovement m, Map<Long, Wallet> wallets, Long correctedBy, Instant revealedAt) {
        List<EntryResponse> entries = m.getEntries().stream()
                .filter(e -> access.canSeeBalance(ctx, wallets.get(e.getWalletId())))
                .map(e -> new EntryResponse(e.getWalletId(), CoinsResponse.of(e.delta()), CoinsResponse.of(e.balanceAfter())))
                .toList();
        User actor = m.getActor();
        boolean correctable = m.getType() != MovementType.EXCHANGE && m.getType() != MovementType.CORRECTION;
        return new MovementResponse(
                m.getId(),
                m.getType(),
                m.getCreatedAt(),
                m.getDescription(),
                m.getAmountCp(),
                CoinsResponse.of(m.requested()),
                m.exchangeFrom(),
                m.getExchangeTo(),
                actor.isActive() ? actor.getUsername() : null,
                actor.getId().equals(ctx.me().getId()),
                ref(ctx, m.getSourceWalletId(), wallets),
                ref(ctx, m.getTargetWalletId(), wallets),
                m.getCorrectsMovementId(),
                correctedBy,
                entries,
                ctx.dm() && ctx.active() && correctable && correctedBy == null,
                ctx.dm() && m.isConcealed() && revealedAt == null,
                revealedAt,
                ctx.dm() && m.getType() == MovementType.THEFT
                        ? new TheftResponse(m.getTheftDc() == null ? null : m.getTheftDc().intValue(),
                                m.getTheftPerception() == null ? null : m.getTheftPerception().intValue(),
                                Boolean.TRUE.equals(m.getTheftNoticed()))
                        : null);
    }
}
