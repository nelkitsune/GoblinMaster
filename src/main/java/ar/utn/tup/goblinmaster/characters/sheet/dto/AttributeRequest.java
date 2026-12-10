package ar.utn.tup.goblinmaster.characters.sheet.dto;

import ar.utn.tup.goblinmaster.characters.sheet.AttributeValueType;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * Alta o edición de un atributo. {@code dmOnly}: secreto, solo para el director de la campaña
 * (queda guardado en esa campaña). Sin {@code dmOnly} es del personaje y se ve en todas sus campañas.
 */
public record AttributeRequest(
        @NotBlank(message = "{validation.attribute.name.required}")
        @Size(max = 60, message = "{validation.attribute.name.size}")
        String name,
        @NotNull(message = "{validation.attribute.value.required}")
        @Size(max = 500, message = "{validation.attribute.value.size}")
        String value,
        @NotNull(message = "{validation.attribute.type.required}")
        AttributeValueType valueType,
        @Min(value = 0, message = "{validation.attribute.order.range}")
        @Max(value = 10_000, message = "{validation.attribute.order.range}")
        Integer displayOrder,
        boolean dmOnly
) {}
