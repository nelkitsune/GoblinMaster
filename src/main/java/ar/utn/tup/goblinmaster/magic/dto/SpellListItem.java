package ar.utn.tup.goblinmaster.magic.dto;

import lombok.Getter;
import lombok.Setter;

import java.util.List;
import java.util.Map;

/** Conjuro en un listado, con los textos ya resueltos en el idioma de la petición. */
@Getter
@Setter
public class SpellListItem {
    private Long id;
    private String name;
    private String alternateName;
    private String schoolCode;
    private String schoolName;
    private Long subschoolId;
    private String subschoolCode;
    private String subschoolName;
    private String summary;
    private String target;
    /** null en conjuros oficiales. */
    private Long ownerUserId;
    private Map<String, Integer> classLevels;
    private String contentLocale;
    private List<String> availableLocales;
}
