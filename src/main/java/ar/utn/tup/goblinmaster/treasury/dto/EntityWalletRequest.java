package ar.utn.tup.goblinmaster.treasury.dto;

import ar.utn.tup.goblinmaster.treasury.WalletVisibility;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Alta o edición de un fondo compartido. {@code visibility} por defecto PRIVATE (solo el
 * director). Los permisos de los jugadores, apagados por defecto.
 */
public record EntityWalletRequest(
        @NotBlank(message = "{validation.treasury.name.required}") @Size(max = 100, message = "{validation.treasury.name.size}") String name,
        @Size(max = 500, message = "{validation.treasury.description.size}") String description,
        WalletVisibility visibility,
        Boolean playersCanDeposit,
        Boolean playersCanWithdraw
) {}
