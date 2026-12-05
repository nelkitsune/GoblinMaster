package ar.utn.tup.goblinmaster.feats.dto;

import ar.utn.tup.goblinmaster.feats.entity.Feats;
import lombok.Getter;
import lombok.Setter;

import java.util.List;

/** Dote con los textos ya resueltos en el idioma de la petición. */
@Getter
@Setter
public class FeatsResponse {
    private Long id;
    private String name;
    /** Nombre en el otro idioma, si existe. */
    private String alternateName;
    private String code;
    private String description;
    private String prerequisitesText;
    private String source;
    private String benefit;
    private String special;
    private List<Feats.Tipo> tipo;
    private String normal;
    private List<PrereqGroupResponse> prereqGroups;
    /** null en dotes oficiales. */
    private Long ownerUserId;
    private String ownerUsername;
    private String ownerUserCode;
    /** Idioma de los textos devueltos ("es" o "en"). */
    private String contentLocale;
    /** Idiomas en los que existe la dote. */
    private List<String> availableLocales;
}
