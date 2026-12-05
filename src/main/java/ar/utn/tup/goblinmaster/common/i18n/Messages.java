package ar.utn.tup.goblinmaster.common.i18n;

import org.springframework.context.MessageSource;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.stereotype.Component;

/**
 * Acceso a los textos de {@code messages*.properties} en el idioma de la petición en curso.
 * <p>
 * Los servicios lanzan excepciones con {@code Messages.t("clave")}; así el mensaje ya sale
 * traducido sin tener que pasar el {@link MessageSource} por todas las capas. Si la clave no
 * existe se devuelve la clave misma, para que el error se note sin romper la respuesta.
 */
@Component
public class Messages {

    private static MessageSource source;

    public Messages(MessageSource messageSource) {
        Messages.source = messageSource;
    }

    public static String t(String key, Object... args) {
        if (source == null) return key;
        return source.getMessage(key, args, key, LocaleContextHolder.getLocale());
    }
}
