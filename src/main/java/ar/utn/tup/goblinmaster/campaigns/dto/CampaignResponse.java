// CampaignResponse.java
package ar.utn.tup.goblinmaster.campaigns.dto;

import java.time.Instant;

public record CampaignResponse(
        Long id,
        String name,
        String description,
        boolean active,
        Long ownerId,
        String game_system,
        String setting,
        String imageUrl,
        String joinCode,
        Instant createdAt,
        Instant updatedAt,
        Instant deletedAt,
        long membersCount,
        /** Solo en GET /api/campaigns/recent: cuándo la abrió el usuario por última vez. */
        Instant lastOpenedAt
) { }
