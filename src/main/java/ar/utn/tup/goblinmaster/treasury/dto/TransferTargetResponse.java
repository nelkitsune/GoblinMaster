package ar.utn.tup.goblinmaster.treasury.dto;

import ar.utn.tup.goblinmaster.treasury.WalletKind;

/** Un monedero al que quien pide puede mandar dinero. */
public record TransferTargetResponse(Long walletId, WalletKind kind, String label, boolean mine) {}
