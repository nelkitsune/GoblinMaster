package ar.utn.tup.goblinmaster.characters.sheet.dto;

import ar.utn.tup.goblinmaster.characters.sheet.AttributeValueType;

/** {@code scope}: CHARACTER (en todas sus campañas) o CAMPAIGN (solo en esta). */
public record AttributeResponse(
        Long id,
        String name,
        String value,
        AttributeValueType valueType,
        int displayOrder,
        boolean dmOnly,
        String scope,
        boolean canEdit
) {}
