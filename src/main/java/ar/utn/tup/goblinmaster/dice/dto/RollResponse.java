package ar.utn.tup.goblinmaster.dice.dto;

import ar.utn.tup.goblinmaster.dice.RollKind;
import ar.utn.tup.goblinmaster.dice.RollVisibility;

import java.time.Instant;
import java.util.List;

/** Una tirada con sus resultados. {@code id} es null en las tiradas sin sesión (no se guardan). */
public record RollResponse(
        Long id,
        Long campaignId,
        RollKind kind,
        RollVisibility visibility,
        String label,
        String baseFormula,
        String attributeName,
        Integer encounterRound,
        Long authorId,
        String authorUsername,
        Instant createdAt,
        List<RollResultResponse> results
) {}
