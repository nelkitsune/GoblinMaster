package ar.utn.tup.goblinmaster.campaigns.encounter.dto;

import ar.utn.tup.goblinmaster.campaigns.encounter.CombatantKind;

import java.time.Instant;
import java.util.List;

public record EncounterResponse(
        Long campaignId,
        int round,
        long version,
        Instant updatedAt,
        List<Combatant> combatants
) {
    public record Combatant(
            int position,
            Long characterId,
            String name,
            CombatantKind kind,
            int hp,
            Integer hpMax,
            int initiativeMod,
            Integer initiativeRoll,
            boolean currentTurn,
            boolean defeated
    ) {}
}
