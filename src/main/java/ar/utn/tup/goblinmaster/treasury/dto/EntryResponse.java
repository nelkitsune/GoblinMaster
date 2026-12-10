package ar.utn.tup.goblinmaster.treasury.dto;

/** Asiento de un movimiento en un monedero: cuánto cambió y cómo quedó. */
public record EntryResponse(Long walletId, CoinsResponse delta, CoinsResponse balanceAfter) {}
