package ar.utn.tup.goblinmaster.common.i18n;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;

import static org.assertj.core.api.Assertions.assertThat;

class LangParamLocaleResolverTest {

    private final LangParamLocaleResolver resolver = new LangParamLocaleResolver();

    private String resolve(String param, String header) {
        MockHttpServletRequest req = new MockHttpServletRequest();
        if (param != null) req.setParameter("lang", param);
        if (header != null) req.addHeader("Accept-Language", header);
        return resolver.resolveLocale(req).getLanguage();
    }

    @Test
    void elParametroLangTienePrioridadSobreElEncabezado() {
        assertThat(resolve("en", "es-AR,es;q=0.9")).isEqualTo("en");
    }

    @Test
    void sinParametroUsaAcceptLanguage() {
        assertThat(resolve(null, "en-US,en;q=0.9")).isEqualTo("en");
    }

    @Test
    void parametroInvalidoSeIgnora() {
        assertThat(resolve("fr", "en")).isEqualTo("en");
    }

    @Test
    void sinNadaUsaEspanol() {
        assertThat(resolve(null, null)).isEqualTo("es");
        assertThat(resolve(null, "de-DE")).isEqualTo("es");
    }
}
