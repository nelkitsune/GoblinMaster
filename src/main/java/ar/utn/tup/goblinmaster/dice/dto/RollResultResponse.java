package ar.utn.tup.goblinmaster.dice.dto;

import ar.utn.tup.goblinmaster.dice.engine.DiceRoller.Part;

import java.util.List;

/**
 * Resultado de un objetivo. Si es un PNJ que hoy está oculto y quien pide es un jugador,
 * {@code characterId} y {@code targetName} llegan en null y {@code hiddenCharacter} en true.
 */
public record RollResultResponse(
        Long characterId,
        String targetName,
        boolean hiddenCharacter,
        String formula,
        int total,
        List<Part> breakdown,
        boolean attributeMissing
) {}
