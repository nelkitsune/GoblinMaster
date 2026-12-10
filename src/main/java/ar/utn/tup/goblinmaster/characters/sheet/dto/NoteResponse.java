package ar.utn.tup.goblinmaster.characters.sheet.dto;

import ar.utn.tup.goblinmaster.characters.sheet.NoteVisibility;

import java.time.Instant;

/** {@code authorUsername} es null si el autor dio de baja su cuenta. */
public record NoteResponse(
        Long id,
        String title,
        String content,
        NoteVisibility visibility,
        Long authorUserId,
        String authorUsername,
        Instant createdAt,
        Instant updatedAt,
        boolean canEdit,
        boolean canDelete
) {}
