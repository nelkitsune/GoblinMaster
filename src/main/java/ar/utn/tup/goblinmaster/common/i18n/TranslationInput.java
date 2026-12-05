package ar.utn.tup.goblinmaster.common.i18n;

import ar.utn.tup.goblinmaster.common.exception.BadRequestException;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Function;
import java.util.function.Predicate;

/**
 * Validación de las traducciones que llegan al crear o editar un contenido.
 * <ul>
 *   <li>Solo se aceptan los idiomas admitidos ("es", "en").</li>
 *   <li>Un idioma con todos sus campos vacíos se ignora.</li>
 *   <li>Un idioma con algún campo cargado necesita nombre.</li>
 *   <li>Tiene que quedar al menos un idioma.</li>
 * </ul>
 */
public final class TranslationInput {

    private TranslationInput() {}

    public static <T> Map<String, T> clean(Map<String, T> input,
                                           Function<T, String> nameGetter,
                                           Predicate<T> isEmpty) {
        Map<String, T> result = new LinkedHashMap<>();
        if (input != null) {
            for (Map.Entry<String, T> e : input.entrySet()) {
                String lang = e.getKey() == null ? null : e.getKey().trim().toLowerCase(java.util.Locale.ROOT);
                if (!AppLocale.isSupported(lang)) {
                    throw new BadRequestException(Messages.t("error.translations.unsupportedLocale", e.getKey()));
                }
                T value = e.getValue();
                if (value == null || isEmpty.test(value)) continue;
                String name = nameGetter.apply(value);
                if (name == null || name.isBlank()) {
                    throw new BadRequestException(Messages.t("error.translations.nameRequired", lang));
                }
                result.put(lang, value);
            }
        }
        if (result.isEmpty()) {
            throw new BadRequestException(Messages.t("validation.translations.required"));
        }
        return result;
    }

    /** True si todos los textos son null o están en blanco. */
    public static boolean allBlank(String... values) {
        for (String v : values) {
            if (v != null && !v.isBlank()) return false;
        }
        return true;
    }

    public static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }
}
