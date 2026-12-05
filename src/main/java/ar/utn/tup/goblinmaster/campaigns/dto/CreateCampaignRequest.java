package ar.utn.tup.goblinmaster.campaigns.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record CreateCampaignRequest(
        @NotBlank(message = "{validation.name.required}")
        @Size(min = 2, max = 60, message = "{validation.campaign.name.size}") String name,
        @Size(max = 500, message = "{validation.campaign.description.size}") String description,
        @Size(max = 120) String game_system,
        @Size(max = 120) String setting
) { }
