package ar.utn.tup.goblinmaster.magic.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

import java.util.Map;

@Getter
@Setter
public class SpellRequest {
    @NotBlank(message = "Ingresá un nombre")
    @Size(max = 255)
    private String name;
    @Size(max = 255)
    private String originalName;
    @NotBlank(message = "Elegí una escuela")
    private String schoolCode;
    private Long subschoolId;
    @Size(max = 128) private String castingTime;
    @Size(max = 128) private String rangeText;
    @Size(max = 128) private String areaText;
    @Size(max = 128) private String durationText;
    @Size(max = 128) private String savingThrow;
    private Boolean spellResistance;
    private Boolean componentsV;
    private Boolean componentsS;
    private Boolean componentsM;
    private Boolean componentsF;
    private Boolean componentsDf;
    @Size(max = 512) private String materialDesc;
    @Size(max = 512) private String focusDesc;
    @Size(max = 512) private String divineFocusDesc;
    @Size(max = 128) private String source;
    @Size(max = 512, message = "El resumen admite hasta 512 caracteres")
    private String summary;
    private String description;
    @Size(max = 255) private String target;
    /** Código de clase → nivel del conjuro (0 a 9). */
    @NotNull(message = "Indicá al menos una clase y su nivel")
    private Map<String, @NotNull @Min(0) @Max(9) Integer> classLevels;
}
