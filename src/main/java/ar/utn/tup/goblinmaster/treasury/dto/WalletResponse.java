package ar.utn.tup.goblinmaster.treasury.dto;

import ar.utn.tup.goblinmaster.treasury.WalletKind;
import ar.utn.tup.goblinmaster.treasury.WalletVisibility;

import java.time.Instant;

/**
 * Un monedero visto por quien pide. {@code balance} es null si no puede ver el saldo (el
 * monedero privado de otro jugador). Los flags {@code can*} dicen qué acciones tiene habilitadas;
 * el backend las vuelve a validar en cada operación.
 */
public record WalletResponse(
        Long id,
        WalletKind kind,
        Long characterId,
        String characterName,
        boolean npc,
        String playerUsername,
        String name,
        String description,
        WalletVisibility visibility,
        boolean playersCanDeposit,
        boolean playersCanWithdraw,
        CoinsResponse balance,
        boolean mine,
        boolean frozen,
        boolean active,
        long version,
        Instant updatedAt,
        boolean canOperate,
        boolean canTransferOut,
        boolean canDepositFromMine,
        boolean canWithdrawToMine,
        boolean canEditVisibility,
        boolean canManage,
        boolean canSeeHistory
) {}
