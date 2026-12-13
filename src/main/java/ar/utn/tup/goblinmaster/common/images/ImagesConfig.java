package ar.utn.tup.goblinmaster.common.images;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpHeaders;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

import java.net.http.HttpClient;
import java.time.Duration;

@Configuration
@EnableConfigurationProperties(ImagesProperties.class)
public class ImagesConfig {

    @Bean
    public ImageServiceClient imageServiceClient(ImagesProperties props) {
        HttpClient http = HttpClient.newBuilder()
                .connectTimeout(props.connectTimeout())
                // Sin redirecciones: el servicio nunca las usa y no hay por qué seguirlas.
                .followRedirects(HttpClient.Redirect.NEVER)
                .build();
        var factory = new JdkClientHttpRequestFactory(http);
        factory.setReadTimeout(props.readTimeout());
        RestClient rest = RestClient.builder()
                .baseUrl(props.serviceUrl())
                .requestFactory(factory)
                .defaultHeader(HttpHeaders.AUTHORIZATION, "Bearer " + props.serviceToken())
                .build();
        return new HttpImageServiceClient(rest, props.maxAttempts(), Duration.ofMillis(300));
    }
}
