package ar.utn.tup.goblinmaster.characters.sheet.dto;

import java.time.Instant;
import java.util.List;

/**
 * Ficha del personaje vista desde una campaña: sus datos, los atributos que el usuario puede ver
 * y lo que puede hacer ({@code canEdit}: editar la ficha; {@code viewerIsDm}: es el director;
 * {@code readOnly}: la campaña está archivada).
 */
public record CharacterSheetResponse(
        Long id,
        Long campaignId,
        Long userId,
        String playerUsername,
        String name,
        boolean isNpc,
        Integer maxHp,
        Integer baseInitiative,
        String imageUrl,
        String description,
        String race,
        String characterClass,
        Integer level,
        String affiliation,
        String location,
        String extraInfo,
        Instant updatedAt,
        boolean visibleToPlayers,
        boolean viewerIsDm,
        boolean canEdit,
        boolean readOnly,
        List<AttributeResponse> attributes
) {}
