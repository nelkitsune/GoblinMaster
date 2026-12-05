package ar.utn.tup.goblinmaster.common.i18n;

import java.util.List;
import java.util.Map;
import java.util.function.Function;

/**
 * Versión de un contenido en el idioma pedido, con respaldo en el otro idioma.
 * <p>
 * Se usa la traducción del idioma pedido si existe; si no, la del otro idioma. Además, cada
 * campo que esté vacío en la traducción elegida se completa con el del otro idioma, así una
 * ficha a medio traducir nunca muestra huecos.
 *
 * @param primary  traducción elegida (puede ser null si el contenido no tiene ninguna)
 * @param fallback traducción del otro idioma, para completar campos vacíos (puede ser null)
 * @param locale   idioma de {@code primary}: el frontend lo compara con el de la interfaz
 *                 para avisar "disponible solo en …"
 */
public record Localized<T>(T primary, T fallback, String locale) {

    public static <T> Localized<T> of(Map<String, T> translations, String lang) {
        String requested = AppLocale.isSupported(lang) ? lang : AppLocale.DEFAULT;
        String other = AppLocale.other(requested);
        T wanted = translations == null ? null : translations.get(requested);
        T alternative = translations == null ? null : translations.get(other);
        if (wanted != null) return new Localized<>(wanted, alternative, requested);
        if (alternative != null) return new Localized<>(alternative, null, other);
        return new Localized<>(null, null, requested);
    }

    /** El campo de la traducción elegida o, si está vacío, el del otro idioma. */
    public String text(Function<T, String> getter) {
        String value = primary == null ? null : getter.apply(primary);
        if (value != null && !value.isBlank()) return value;
        String backup = fallback == null ? null : getter.apply(fallback);
        return backup != null && !backup.isBlank() ? backup : null;
    }

    /** El campo solo en el otro idioma (por ejemplo, el nombre alternativo). */
    public String otherText(Function<T, String> getter) {
        if (fallback == null) return null;
        String value = getter.apply(fallback);
        return value != null && !value.isBlank() ? value : null;
    }

    /** Idiomas en los que existe una traducción con nombre, en orden es, en. */
    public static <T> List<String> available(Map<String, T> translations, Function<T, String> nameGetter) {
        if (translations == null) return List.of();
        return AppLocale.SUPPORTED.stream()
                .filter(code -> {
                    T t = translations.get(code);
                    String name = t == null ? null : nameGetter.apply(t);
                    return name != null && !name.isBlank();
                })
                .toList();
    }
}
