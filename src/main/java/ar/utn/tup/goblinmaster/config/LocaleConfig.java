package ar.utn.tup.goblinmaster.config;

import ar.utn.tup.goblinmaster.common.i18n.LangParamLocaleResolver;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.LocaleResolver;

/** Resolución del idioma de cada petición (ver {@link LangParamLocaleResolver}). */
@Configuration
public class LocaleConfig {

    /** El nombre del bean tiene que ser "localeResolver" para que Spring MVC lo use. */
    @Bean
    public LocaleResolver localeResolver() {
        return new LangParamLocaleResolver();
    }
}
