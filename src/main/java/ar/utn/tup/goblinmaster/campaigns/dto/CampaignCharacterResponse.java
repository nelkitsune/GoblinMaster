package ar.utn.tup.goblinmaster.campaigns.dto;

/**
 * Personaje en la lista de la campaña. {@code visibleToPlayers} solo importa en los PNJ (a los
 * jugadores únicamente les llegan los visibles).
 */
public record CampaignCharacterResponse(
        Long id,
        Long campaignId,
        Long characterId,
        String characterName,
        Boolean isNpc,
        java.time.Instant deletedAt,
        Boolean isDeleted,
        Long userId,
        String playerUsername,
        String imageUrl,
        String race,
        String characterClass,
        Integer level,
        boolean visibleToPlayers
) {}
