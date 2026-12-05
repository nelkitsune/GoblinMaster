package ar.utn.tup.goblinmaster.rules.dto;

import java.util.List;

/**
 * Regla con los textos ya resueltos en el idioma de la petición.
 *
 * @param alternateName    nombre en el otro idioma, si existe
 * @param contentLocale    idioma de los textos devueltos ("es" o "en")
 * @param availableLocales idiomas en los que existe la regla
 */
public record RuleResponse(
        Long id,
        String name,
        String alternateName,
        String description,
        String pages,
        String books,
        boolean isCustom,
        Long ownerUserId,
        String contentLocale,
        List<String> availableLocales
) {}
