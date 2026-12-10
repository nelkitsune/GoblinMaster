package ar.utn.tup.goblinmaster.treasury.dto;

import ar.utn.tup.goblinmaster.treasury.WalletKind;

/**
 * Origen o destino de un movimiento. {@code hidden}: el monedero es de un PNJ que los jugadores
 * no ven; entonces van sin id ni nombre.
 */
public record WalletRefResponse(Long walletId, WalletKind kind, String label, boolean hidden) {}
