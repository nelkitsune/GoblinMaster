package ar.utn.tup.goblinmaster.common.i18n;

import java.util.Locale;

/**
 * Patrón LIKE "contiene" para las búsquedas por nombre. Escapa los comodines del usuario
 * con '!' (las consultas declaran {@code escape '!'}), así "50%" busca el texto literal.
 */
public final class SearchPattern {

    public static final char ESCAPE = '!';

    private SearchPattern() {}

    /** null si no hay texto para buscar. */
    public static String contains(String q) {
        if (q == null || q.isBlank()) return null;
        String escaped = q.trim().toLowerCase(Locale.ROOT)
                .replace("!", "!!").replace("%", "!%").replace("_", "!_");
        return "%" + escaped + "%";
    }
}
