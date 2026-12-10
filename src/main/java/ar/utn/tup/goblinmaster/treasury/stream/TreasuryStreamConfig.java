package ar.utn.tup.goblinmaster.treasury.stream;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

import java.util.concurrent.ThreadPoolExecutor;

/** Hilos para repartir los eventos y el latido periódico de los streams. */
@Configuration
@EnableScheduling
public class TreasuryStreamConfig {

    @Bean(name = "treasuryStreamExecutor")
    ThreadPoolTaskExecutor treasuryStreamExecutor() {
        ThreadPoolTaskExecutor ex = new ThreadPoolTaskExecutor();
        ex.setThreadNamePrefix("treasury-sse-");
        ex.setCorePoolSize(2);
        ex.setMaxPoolSize(4);
        ex.setQueueCapacity(1_000);
        // Con la cola llena, reparte el hilo que publicó (ya después del commit): más lento, pero no se pierde.
        ex.setRejectedExecutionHandler(new ThreadPoolExecutor.CallerRunsPolicy());
        return ex;
    }
}
