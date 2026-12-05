package ar.utn.tup.goblinmaster.common.i18n;

import org.springframework.context.i18n.LocaleContextHolder;

import java.util.List;
import java.util.Locale;

/**
 * Idiomas que admite la aplicación. El idioma de cada petición lo decide
 * {@link LangParamLocaleResolver} y queda disponible en {@link LocaleContextHolder}.
 */
public final class AppLocale {

    public static final String ES = "es";
    public static final String EN = "en";
    public static final String DEFAULT = ES;
    /** En este orden se listan los idiomas disponibles de un contenido. */
    public static final List<String> SUPPORTED = List.of(ES, EN);

    private AppLocale() {}

    /** Idioma de la petición en curso ("es" o "en"). */
    public static String current() {
        return normalize(LocaleContextHolder.getLocale());
    }

    public static String normalize(Locale locale) {
        return locale != null && EN.equals(locale.getLanguage()) ? EN : DEFAULT;
    }

    public static boolean isSupported(String code) {
        return code != null && SUPPORTED.contains(code);
    }

    /** "es" → "en" y viceversa. */
    public static String other(String lang) {
        return EN.equals(lang) ? ES : EN;
    }
}
