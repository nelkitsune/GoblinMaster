package ar.utn.tup.goblinmaster.characters.sheet.dto;

import ar.utn.tup.goblinmaster.characters.sheet.NoteVisibility;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record NoteRequest(
        @NotBlank(message = "{validation.note.title.required}")
        @Size(max = 150, message = "{validation.note.title.size}")
        String title,
        @NotBlank(message = "{validation.note.content.required}")
        @Size(max = 10_000, message = "{validation.note.content.size}")
        String content,
        @NotNull(message = "{validation.note.visibility.required}")
        NoteVisibility visibility
) {}
