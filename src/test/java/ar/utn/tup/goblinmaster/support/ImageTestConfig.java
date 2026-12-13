package ar.utn.tup.goblinmaster.support;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;

/** Reemplaza el servicio de imágenes por una versión en memoria en todos los IT. */
@TestConfiguration(proxyBeanMethods = false)
public class ImageTestConfig {

    @Bean
    @Primary
    public FakeImageServiceClient fakeImageServiceClient() {
        return new FakeImageServiceClient();
    }
}
