package com.guessanswer.backend.game;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;
import java.util.List;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.random.RandomGenerator;

/**
 * Wires the shared building blocks of the game.
 * Every value can be overridden in application.properties, for example:
 *   game.seconds-per-question=10
 */
@Configuration
public class GameConfiguration {

    @Bean
    public Clock gameClock() {
        return Clock.systemUTC();
    }

    @Bean
    public RandomGenerator gameRandom() {
        return RandomGenerator.getDefault();
    }

    /** Runs bot guesses and phase changes in the background. Daemon threads never block shutdown. */
    @Bean
    public ScheduledExecutorService gameScheduler() {
        return Executors.newScheduledThreadPool(4, task -> {
            Thread thread = new Thread(task, "game-scheduler");
            thread.setDaemon(true);
            return thread;
        });
    }

    @Bean
    public GameConfig gameConfig(@Value("${game.seconds-per-question:20}") int secondsPerQuestion) {
        return new GameConfig(3, 3, secondsPerQuestion, List.of(1, 2, 3));
    }

    @Bean
    public GameTimings gameTimings(@Value("${game.get-ready-millis:3000}") long getReadyMillis,
                                   @Value("${game.reveal-pause-millis:4000}") long revealPauseMillis) {
        return new GameTimings(getReadyMillis, revealPauseMillis);
    }
}
