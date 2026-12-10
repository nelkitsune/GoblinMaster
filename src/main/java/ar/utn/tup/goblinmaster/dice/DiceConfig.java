package ar.utn.tup.goblinmaster.dice;

import ar.utn.tup.goblinmaster.dice.engine.DiceRoller;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.security.SecureRandom;

@Configuration
public class DiceConfig {

    /** Generador criptográfico: nadie puede predecir la próxima tirada a partir de las anteriores. */
    @Bean
    public DiceRoller diceRoller() {
        return new DiceRoller(new SecureRandom());
    }
}
