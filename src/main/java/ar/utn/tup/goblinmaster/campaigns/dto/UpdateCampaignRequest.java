package ar.utn.tup.goblinmaster.campaigns.dto;

import jakarta.validation.constraints.Size;

/**
 * Actualización parcial: los campos nulos no se modifican.
 * La imagen se cambia con POST /api/campaigns/{id}/image.
 */
public record UpdateCampaignRequest(
        @Size(min = 2, max = 60, message = "El nombre debe tener entre 2 y 60 caracteres") String name,
        @Size(max = 500, message = "La descripción admite hasta 500 caracteres") String description,
        @Size(max = 120) String game_system,
        @Size(max = 120) String setting,
        Boolean active
) { }
