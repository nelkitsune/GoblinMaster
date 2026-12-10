package ar.utn.tup.goblinmaster.treasury.dto;

import java.util.List;

/**
 * La tesorería vista por quien pide. {@code visibleTotal}: la suma de los saldos que puede ver
 * (el director, todos los monederos no congelados).
 */
public record TreasurySummaryResponse(
        Long campaignId,
        boolean viewerIsDm,
        boolean readOnly,
        SettingsResponse settings,
        List<WalletResponse> characterWallets,
        List<WalletResponse> entityWallets,
        List<TransferTargetResponse> transferTargets,
        CoinsResponse visibleTotal
) {}
