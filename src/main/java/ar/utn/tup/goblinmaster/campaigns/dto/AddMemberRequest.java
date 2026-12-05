package ar.utn.tup.goblinmaster.campaigns.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

/**
 * Alta directa de un miembro por el dueño de la campaña.
 * Solo se admite el rol PLAYER: la propiedad se cede con transfer-owner.
 */
public record AddMemberRequest(
        @NotNull(message = "{validation.member.user.required}") Long userId,
        @Pattern(regexp = "PLAYER", message = "{validation.member.role.player}") String role
) { }
