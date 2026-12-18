package com.guessanswer.backend.game;

import com.guessanswer.backend.domain.Answer;
import com.guessanswer.backend.domain.Question;
import com.guessanswer.backend.service.AnswerMatchingService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.ArrayList;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GameSessionTest {

    private static final String PLAYER_ONE = "p1";
    private static final String PLAYER_TWO = "p2";

    /** A clock the test can move forward by hand, so no test ever sleeps. */
    private static class MovableClock extends Clock {
        private Instant currentTime = Instant.parse("2026-01-01T10:00:00Z");

        void advance(Duration amount) {
            currentTime = currentTime.plus(amount);
        }

        @Override
        public ZoneId getZone() {
            return ZoneId.of("UTC");
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return currentTime;
        }
    }

    private MovableClock clock;
    private GameSession session;

    @BeforeEach
    void setUp() {
        clock = new MovableClock();

        Question festivals = new Question("Name a festival", "Festivals");
        festivals.addAnswer(new Answer("Diwali", 60, Set.of("deepavali")));
        festivals.addAnswer(new Answer("Holi", 40, Set.of()));

        Question breakfast = new Question("Name a breakfast", "Food");
        breakfast.addAnswer(new Answer("Idli", 70, Set.of()));
        breakfast.addAnswer(new Answer("Dosa", 30, Set.of()));

        // Small match for fast tests: 2 rounds, 1 question each, 10 seconds, multipliers x1 and x2.
        GameConfig config = new GameConfig(2, 1, 10, List.of(1, 2));
        session = new GameSession("s1", List.of(PLAYER_ONE, PLAYER_TWO),
                List.of(festivals, breakfast), config, new AnswerMatchingService(), clock);
    }

    @Test
    void guessBeforeTheFirstQuestionIsRejected() {
        assertEquals(ClaimStatus.NOT_ACTIVE, session.claimAnswer(PLAYER_ONE, "diwali").status());
    }

    @Test
    void firstClaimWinsAndTheOtherPlayerGetsNothing() {
        session.startNextQuestion();

        ClaimResult first = session.claimAnswer(PLAYER_ONE, "diwali");
        ClaimResult second = session.claimAnswer(PLAYER_TWO, "Deepavali");

        assertEquals(ClaimStatus.CLAIMED, first.status());
        assertEquals(60, first.pointsAwarded());
        assertEquals(ClaimStatus.ALREADY_CLAIMED, second.status());
        assertEquals(0, second.pointsAwarded());
        assertEquals(PLAYER_ONE, second.claimedBy());
        assertEquals(60, session.snapshot().scores().get(PLAYER_ONE));
        assertEquals(0, session.snapshot().scores().get(PLAYER_TWO));
    }

    @Test
    void differentPlayersCanClaimDifferentAnswers() {
        session.startNextQuestion();
        session.claimAnswer(PLAYER_ONE, "diwali");
        ClaimResult result = session.claimAnswer(PLAYER_TWO, "holi");

        assertEquals(ClaimStatus.CLAIMED, result.status());
        assertEquals(40, result.pointsAwarded());
    }

    @Test
    void wrongGuessScoresNothing() {
        session.startNextQuestion();
        ClaimResult result = session.claimAnswer(PLAYER_ONE, "christmas");

        assertEquals(ClaimStatus.NO_MATCH, result.status());
        assertEquals(0, session.snapshot().scores().get(PLAYER_ONE));
    }

    @Test
    void questionEndsWhenEveryAnswerIsClaimed() {
        session.startNextQuestion();
        session.claimAnswer(PLAYER_ONE, "diwali");
        session.claimAnswer(PLAYER_TWO, "holi");

        assertEquals(GameStatus.QUESTION_OVER, session.getStatus());
        assertEquals(ClaimStatus.NOT_ACTIVE, session.claimAnswer(PLAYER_ONE, "diwali").status());
    }

    @Test
    void questionEndsWhenTheTimerRunsOut() {
        session.startNextQuestion();
        clock.advance(Duration.ofSeconds(9));
        assertEquals(GameStatus.QUESTION_ACTIVE, session.getStatus());

        clock.advance(Duration.ofSeconds(1));
        assertEquals(GameStatus.QUESTION_OVER, session.getStatus());
        assertEquals(ClaimStatus.NOT_ACTIVE, session.claimAnswer(PLAYER_ONE, "diwali").status());
    }

    @Test
    void secondRoundAppliesTheMultiplier() {
        session.startNextQuestion();
        clock.advance(Duration.ofSeconds(10));
        session.startNextQuestion();

        ClaimResult result = session.claimAnswer(PLAYER_ONE, "idli");

        assertEquals(140, result.pointsAwarded()); // 70 x 2
        assertEquals(2, session.snapshot().roundNumber());
        assertEquals(2, session.snapshot().multiplier());
    }

    @Test
    void cannotStartNextQuestionWhileOneIsLive() {
        session.startNextQuestion();
        assertThrows(IllegalStateException.class, () -> session.startNextQuestion());
    }

    @Test
    void unknownPlayerIsRejected() {
        session.startNextQuestion();
        assertThrows(IllegalArgumentException.class, () -> session.claimAnswer("stranger", "diwali"));
    }

    @Test
    void matchFinishesAfterTheLastQuestionAndNamesTheWinner() {
        session.startNextQuestion();
        session.claimAnswer(PLAYER_ONE, "diwali");   // p1: 60
        clock.advance(Duration.ofSeconds(10));
        session.startNextQuestion();
        session.claimAnswer(PLAYER_TWO, "idli");     // p2: 140
        clock.advance(Duration.ofSeconds(10));
        session.startNextQuestion();                  // no more questions

        assertEquals(GameStatus.FINISHED, session.getStatus());
        assertEquals(List.of(PLAYER_TWO), session.getWinnerIds());
        assertEquals(List.of(PLAYER_TWO), session.snapshot().winnerIds());
    }

    @Test
    void equalScoresReturnBothPlayersAsWinners() {
        session.startNextQuestion();
        session.claimAnswer(PLAYER_ONE, "diwali");   // p1: 60
        clock.advance(Duration.ofSeconds(10));
        session.startNextQuestion();
        session.claimAnswer(PLAYER_TWO, "dosa");     // p2: 30 x 2 = 60
        clock.advance(Duration.ofSeconds(10));
        session.startNextQuestion();

        assertEquals(List.of(PLAYER_ONE, PLAYER_TWO), session.getWinnerIds());
    }

    @Test
    void winnerIsEmptyUntilTheMatchIsFinished() {
        session.startNextQuestion();
        assertTrue(session.getWinnerIds().isEmpty());
    }

    @Test
    void snapshotHidesUnclaimedAnswersUntilTheQuestionIsOver() {
        session.startNextQuestion();
        session.claimAnswer(PLAYER_ONE, "holi");

        GameSnapshot during = session.snapshot();
        BoardEntry diwaliSlot = during.board().get(0);
        BoardEntry holiSlot = during.board().get(1);
        assertEquals(false, diwaliSlot.revealed());
        assertNull(diwaliSlot.answerText());
        assertNull(diwaliSlot.points());
        assertEquals(true, holiSlot.revealed());
        assertEquals("Holi", holiSlot.answerText());
        assertEquals(PLAYER_ONE, holiSlot.claimedByPlayerId());
        assertEquals(10, during.secondsRemaining());

        clock.advance(Duration.ofSeconds(10));
        GameSnapshot after = session.snapshot();
        assertEquals("Diwali", after.board().get(0).answerText());
        assertNull(after.board().get(0).claimedByPlayerId());
    }

    @Test
    void simultaneousGuessesForTheSameAnswerCreateExactlyOneWinner() throws Exception {
        int attempts = 200;
        for (int attempt = 0; attempt < attempts; attempt++) {
            setUp();
            session.startNextQuestion();

            ExecutorService pool = Executors.newFixedThreadPool(2);
            CountDownLatch startTogether = new CountDownLatch(1);
            List<Future<ClaimResult>> results = new ArrayList<>();
            for (String playerId : List.of(PLAYER_ONE, PLAYER_TWO)) {
                results.add(pool.submit(() -> {
                    startTogether.await();
                    return session.claimAnswer(playerId, "diwali");
                }));
            }
            startTogether.countDown();

            int claimedCount = 0;
            for (Future<ClaimResult> result : results) {
                if (result.get().status() == ClaimStatus.CLAIMED) {
                    claimedCount++;
                }
            }
            pool.shutdown();

            assertEquals(1, claimedCount);
            int totalPoints = session.snapshot().scores().values().stream().mapToInt(Integer::intValue).sum();
            assertEquals(60, totalPoints); // points were awarded once, not twice
        }
    }
}
