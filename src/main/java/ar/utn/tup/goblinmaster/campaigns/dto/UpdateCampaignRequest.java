package ar.utn.tup.goblinmaster.campaigns.dto;

import jakarta.validation.constraints.Size;

/**
 * Actualización parcial: los campos nulos no se modifican.
 * La imagen se cambia con POST /api/campaigns/{id}/image.
 */
public record UpdateCampaignRequest(
        @Size(min = 2, max = 60, message = "{validation.campaign.name.size}") String name,
        @Size(max = 500, message = "{validation.campaign.description.size}") String description,
        @Size(max = 120) String game_system,
        @Size(max = 120) String setting,
        Boolean active
) { }
