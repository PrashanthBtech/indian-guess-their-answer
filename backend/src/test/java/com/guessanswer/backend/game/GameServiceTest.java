package com.guessanswer.backend.game;

import com.guessanswer.backend.domain.Answer;
import com.guessanswer.backend.domain.Question;
import com.guessanswer.backend.service.AnswerMatchingService;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Plays real games with the real scheduler (no Spring, no database).
 * Pauses are shortened so a whole match takes a couple of seconds.
 */
class GameServiceTest {

    private static final long GET_READY_MILLIS = 50;
    private static final long REVEAL_PAUSE_MILLIS = 50;

    private final List<Question> questions = buildQuestions();

    private static List<Question> buildQuestions() {
        Question first = new Question("First test question", "Test");
        first.addAnswer(new Answer("alpha", 50, Set.of()));
        first.addAnswer(new Answer("beta", 30, Set.of()));
        first.addAnswer(new Answer("gamma", 20, Set.of()));

        Question second = new Question("Second test question", "Test");
        second.addAnswer(new Answer("delta", 50, Set.of()));
        second.addAnswer(new Answer("epsilon", 30, Set.of()));
        second.addAnswer(new Answer("zeta", 20, Set.of()));
        return List.of(first, second);
    }

    private GameService buildService(int secondsPerQuestion, long randomSeed) {
        ScheduledExecutorService scheduler = Executors.newScheduledThreadPool(4, task -> {
            Thread thread = new Thread(task);
            thread.setDaemon(true);
            return thread;
        });
        GameConfig config = new GameConfig(1, 2, secondsPerQuestion, List.of(1));
        return new GameService(
                () -> questions,
                new AnswerMatchingService(),
                config,
                new GameTimings(GET_READY_MILLIS, REVEAL_PAUSE_MILLIS),
                Clock.systemUTC(),
                scheduler,
                new Random(randomSeed));
    }

    @Test
    void humanClaimingEverythingFinishesTheMatchAndAllPointsAreAwarded() throws Exception {
        GameService service = buildService(10, 1);
        StartedGame started = service.startBotGame("Sai", BotDifficulty.HARD);

        long deadline = System.currentTimeMillis() + 8_000;
        GameSnapshot snapshot = service.getGame(started.gameId()).game();
        while (snapshot.status() != GameStatus.FINISHED && System.currentTimeMillis() < deadline) {
            if (snapshot.status() == GameStatus.QUESTION_ACTIVE) {
                // The human tries every word. Words from the other question simply do not match.
                for (String word : List.of("alpha", "beta", "gamma", "delta", "epsilon", "zeta")) {
                    service.submitGuess(started.gameId(), started.humanPlayerId(), word);
                }
            }
            Thread.sleep(20);
            snapshot = service.getGame(started.gameId()).game();
        }

        assertEquals(GameStatus.FINISHED, snapshot.status());
        int humanScore = snapshot.scores().get(started.humanPlayerId());
        int botScore = snapshot.scores().get(started.botPlayerId());
        assertEquals(200, humanScore + botScore); // two questions x 100 points, nothing lost or doubled
        assertTrue(humanScore > 0);
        assertTrue(snapshot.winnerIds().size() >= 1);
    }

    @Test
    void botScoresOnItsOwnWhenTheHumanDoesNothing() throws Exception {
        GameService service = buildService(12, 1);
        StartedGame started = service.startBotGame("Sai", BotDifficulty.HARD);

        long deadline = System.currentTimeMillis() + 14_000;
        int botScore = 0;
        while (botScore == 0 && System.currentTimeMillis() < deadline) {
            Thread.sleep(100);
            botScore = service.getGame(started.gameId()).game().scores().get(started.botPlayerId());
        }
        assertTrue(botScore > 0, "bot never claimed an answer");
    }

    @Test
    void humanNameAndBotNameAreReturned() {
        GameService service = buildService(10, 1);
        StartedGame started = service.startBotGame("Sai", BotDifficulty.EASY);

        GameView view = service.getGame(started.gameId());
        assertEquals("Sai", view.playerNames().get(started.humanPlayerId()));
        assertEquals("Computer", view.playerNames().get(started.botPlayerId()));
        assertEquals(GameStatus.NOT_STARTED, view.game().status());
    }

    @Test
    void unknownGameIsRejected() {
        GameService service = buildService(10, 1);
        assertThrows(GameNotFoundException.class, () -> service.getGame("does-not-exist"));
        assertThrows(GameNotFoundException.class,
                () -> service.submitGuess("does-not-exist", "player", "alpha"));
    }

    @Test
    void onlyTheHumanPlayerCanSubmitGuesses() {
        GameService service = buildService(10, 1);
        StartedGame started = service.startBotGame("Sai", BotDifficulty.EASY);

        assertThrows(IllegalArgumentException.class,
                () -> service.submitGuess(started.gameId(), started.botPlayerId(), "alpha"));
        assertThrows(IllegalArgumentException.class,
                () -> service.submitGuess(started.gameId(), "stranger", "alpha"));
    }
}
