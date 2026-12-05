package ar.utn.tup.goblinmaster.campaigns.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import jakarta.validation.constraints.Pattern;

/**
 * Alta directa de un miembro por el dueño de la campaña.
 * Solo se admite el rol PLAYER: la propiedad se cede con transfer-owner.
 */
/**
 * Alta de un jugador por su código de jugador (el que ve en su perfil y comparte a propósito).
 * No se acepta el id interno: permitiría sumar a cualquiera y averiguar qué ids existen.
 */
public record AddMemberRequest(
        @NotBlank(message = "{validation.member.user.required}") @Size(max = 50) String userCode,
        @Pattern(regexp = "PLAYER", message = "{validation.member.role.player}") String role
) { }
