package ar.utn.tup.goblinmaster.common.i18n;

import java.text.Collator;
import java.util.Comparator;
import java.util.Locale;
import java.util.function.Function;

/** Orden alfabético según las reglas del idioma (acentos y mayúsculas no cuentan). */
public final class LocalizedSort {

    private LocalizedSort() {}

    public static <T> Comparator<T> byName(String lang, Function<T, String> name) {
        Collator collator = Collator.getInstance(Locale.forLanguageTag(lang));
        collator.setStrength(Collator.PRIMARY);
        return Comparator.comparing(t -> {
            String n = name.apply(t);
            return n == null ? "" : n;
        }, collator);
    }
}
