package ar.utn.tup.goblinmaster.magic.dto;

import lombok.Getter;
import lombok.Setter;

import java.util.List;
import java.util.Map;

/** Ficha de un conjuro con los textos ya resueltos en el idioma de la petición. */
@Getter
@Setter
public class SpellResponse {
    private Long id;
    private String name;
    /** Nombre en el otro idioma, si existe. */
    private String alternateName;
    private String schoolCode;
    private String schoolName;
    private Long subschoolId;
    private String subschoolCode;
    private String subschoolName;
    private String castingTime;
    private String rangeText;
    private String areaText;
    private String durationText;
    private String savingThrow;
    private boolean spellResistance;
    private boolean componentsV;
    private boolean componentsS;
    private boolean componentsM;
    private boolean componentsF;
    private boolean componentsDf;
    private String materialDesc;
    private String focusDesc;
    private String divineFocusDesc;
    private String source;
    private String summary;
    private String description;
    private String target;
    /** null en conjuros oficiales. */
    private Long ownerUserId;
    private Map<String, Integer> classLevels;
    /** Idioma de los textos devueltos ("es" o "en"). */
    private String contentLocale;
    /** Idiomas en los que existe el conjuro. */
    private List<String> availableLocales;
}
