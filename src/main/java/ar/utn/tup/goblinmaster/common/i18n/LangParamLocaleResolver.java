package ar.utn.tup.goblinmaster.common.i18n;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.servlet.i18n.AcceptHeaderLocaleResolver;

import java.util.Locale;

/**
 * Decide el idioma de cada petición:
 * <ol>
 *   <li>el parámetro {@code ?lang=es|en}, que usa el frontend para ver una ficha en el otro idioma;</li>
 *   <li>el encabezado {@code Accept-Language}, con el idioma de la interfaz;</li>
 *   <li>español por defecto.</li>
 * </ol>
 */
public class LangParamLocaleResolver extends AcceptHeaderLocaleResolver {

    public static final String PARAM = "lang";

    public LangParamLocaleResolver() {
        setSupportedLocales(AppLocale.SUPPORTED.stream().map(Locale::forLanguageTag).toList());
        setDefaultLocale(Locale.forLanguageTag(AppLocale.DEFAULT));
    }

    @Override
    public Locale resolveLocale(HttpServletRequest request) {
        String lang = request.getParameter(PARAM);
        if (lang != null) {
            String code = lang.trim().toLowerCase(Locale.ROOT);
            if (AppLocale.isSupported(code)) return Locale.forLanguageTag(code);
        }
        return super.resolveLocale(request);
    }
}
