package ar.utn.tup.goblinmaster.treasury.dto;

import ar.utn.tup.goblinmaster.treasury.WalletVisibility;
import jakarta.validation.constraints.NotNull;

public record VisibilityRequest(
        @NotNull(message = "{validation.treasury.visibility.required}") WalletVisibility visibility
) {}
