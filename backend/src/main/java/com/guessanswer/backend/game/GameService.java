package com.guessanswer.backend.game;

import com.guessanswer.backend.domain.Question;
import com.guessanswer.backend.service.AnswerMatchingService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Future;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.random.RandomGenerator;

/**
 * Runs live games against a computer opponent.
 *
 * It owns the "clock work" that GameSession deliberately does not do:
 *  - starts the first question after a short "get ready" pause,
 *  - fires the bot's planned guesses at the right moments,
 *  - notices when a question is over and starts the next one after a reveal pause,
 *  - throws away games nobody has touched for a while.
 *
 * Players only call startBotGame(), submitGuess() and getGame().
 */
@Service
public class GameService {

    private static final Logger log = LoggerFactory.getLogger(GameService.class);

    static final String HUMAN_PLAYER_ID = "player";
    static final String BOT_PLAYER_ID = "bot";
    private static final String BOT_DISPLAY_NAME = "Computer";
    private static final long IDLE_GAME_LIMIT_MILLIS = Duration.ofMinutes(30).toMillis();
    // Gives the timer-watch task a tiny head start past the deadline so it never fires early.
    private static final long TIMER_WATCH_GRACE_MILLIS = 50;

    /** One running game plus the background tasks that belong to it. */
    private static class LiveGame {
        final GameSession session;
        final BotOpponent bot;
        final Map<String, String> playerNames;
        final List<Future<?>> pendingTasks = new ArrayList<>();
        int questionSerial = 0;          // which question is live; lets late bot tasks recognise they are stale
        boolean nextQuestionScheduled = false;
        volatile Instant lastTouchedAt;

        LiveGame(GameSession session, BotOpponent bot, Map<String, String> playerNames, Instant now) {
            this.session = session;
            this.bot = bot;
            this.playerNames = playerNames;
            this.lastTouchedAt = now;
        }
    }

    private final Map<String, LiveGame> liveGames = new ConcurrentHashMap<>();

    private final QuestionBank questionBank;
    private final AnswerMatchingService matchingService;
    private final GameConfig config;
    private final GameTimings timings;
    private final Clock clock;
    private final ScheduledExecutorService scheduler;
    private final RandomGenerator random;

    public GameService(QuestionBank questionBank,
                       AnswerMatchingService matchingService,
                       GameConfig config,
                       GameTimings timings,
                       Clock clock,
                       ScheduledExecutorService scheduler,
                       RandomGenerator random) {
        this.questionBank = questionBank;
        this.matchingService = matchingService;
        this.config = config;
        this.timings = timings;
        this.clock = clock;
        this.scheduler = scheduler;
        this.random = random;
        scheduler.scheduleWithFixedDelay(this::removeIdleGames, 1, 1, TimeUnit.MINUTES);
    }

    // ---------------------------------------------------------------- public API

    /** Creates a match against the computer. The first question starts after the get-ready pause. */
    public StartedGame startBotGame(String playerName, BotDifficulty difficulty) {
        List<Question> matchQuestions =
                QuestionPicker.pickRandom(questionBank.allQuestions(), config.totalQuestions(), random);

        String gameId = UUID.randomUUID().toString();
        GameSession session = new GameSession(gameId, List.of(HUMAN_PLAYER_ID, BOT_PLAYER_ID),
                matchQuestions, config, matchingService, clock);
        BotOpponent bot = new BotOpponent(BOT_PLAYER_ID, difficulty, random);

        Map<String, String> playerNames = new LinkedHashMap<>();
        playerNames.put(HUMAN_PLAYER_ID, playerName);
        playerNames.put(BOT_PLAYER_ID, BOT_DISPLAY_NAME);

        LiveGame live = new LiveGame(session, bot, playerNames, clock.instant());
        liveGames.put(gameId, live);
        scheduleTask(live, timings.getReadyMillis(), () -> startNextQuestion(live));

        return new StartedGame(gameId, HUMAN_PLAYER_ID, BOT_PLAYER_ID, playerNames);
    }

    /** The human player submits a guess. First claim wins, same as against a person. */
    public ClaimResult submitGuess(String gameId, String playerId, String guess) {
        if (!HUMAN_PLAYER_ID.equals(playerId)) {
            throw new IllegalArgumentException("Unknown player: " + playerId);
        }
        LiveGame live = findGame(gameId);
        ClaimResult result = live.session.claimAnswer(playerId, guess);
        afterPossibleChange(live);
        return result;
    }

    /** Current state of the game. The browser polls this until WebSockets arrive. */
    public GameView getGame(String gameId) {
        LiveGame live = findGame(gameId);
        afterPossibleChange(live);
        return new GameView(live.session.snapshot(), live.playerNames);
    }

    // ---------------------------------------------------------------- phase changes

    /** Starts a question and sets up everything that must happen during it. */
    private void startNextQuestion(LiveGame live) {
        synchronized (live) {
            try {
                live.session.startNextQuestion();
            } catch (IllegalStateException alreadyRunning) {
                return; // a duplicate task lost the race, nothing to do
            }
            live.nextQuestionScheduled = false;

            if (live.session.getStatus() != GameStatus.QUESTION_ACTIVE) {
                return; // the match just finished
            }
            live.questionSerial++;
            int serialOfThisQuestion = live.questionSerial;
            long questionMillis = config.secondsPerQuestion() * 1000L;

            Question question = live.session.activeQuestion().orElseThrow();
            for (PlannedGuess plannedGuess : live.bot.planGuesses(question, questionMillis)) {
                scheduleTask(live, plannedGuess.delayMillis(),
                        () -> playBotGuess(live, serialOfThisQuestion, plannedGuess.guessText()));
            }
            // A watcher wakes up at the deadline so the game moves on even if nobody polls.
            scheduleTask(live, questionMillis + TIMER_WATCH_GRACE_MILLIS, () -> afterPossibleChange(live));
        }
    }

    private void playBotGuess(LiveGame live, int serialOfPlannedQuestion, String guessText) {
        synchronized (live) {
            if (live.questionSerial != serialOfPlannedQuestion) {
                return; // that question is long gone
            }
        }
        live.session.claimAnswer(live.bot.getBotPlayerId(), guessText);
        afterPossibleChange(live);
    }

    /**
     * Call after anything that could have ended the question (a claim, the timer, a poll).
     * If the question is over, schedule the next one once, after the reveal pause.
     */
    private void afterPossibleChange(LiveGame live) {
        synchronized (live) {
            if (live.session.getStatus() == GameStatus.QUESTION_OVER && !live.nextQuestionScheduled) {
                live.nextQuestionScheduled = true;
                scheduleTask(live, timings.revealPauseMillis(), () -> startNextQuestion(live));
            }
        }
    }

    // ---------------------------------------------------------------- housekeeping

    private LiveGame findGame(String gameId) {
        LiveGame live = liveGames.get(gameId);
        if (live == null) {
            throw new GameNotFoundException(gameId);
        }
        live.lastTouchedAt = clock.instant();
        return live;
    }

    /** Schedules a background task for a game. Errors are logged instead of silently swallowed. */
    private void scheduleTask(LiveGame live, long delayMillis, Runnable task) {
        Future<?> future = scheduler.schedule(() -> {
            try {
                task.run();
            } catch (RuntimeException problem) {
                log.error("Background game task failed", problem);
            }
        }, Math.max(0, delayMillis), TimeUnit.MILLISECONDS);

        synchronized (live) {
            live.pendingTasks.removeIf(Future::isDone);
            live.pendingTasks.add(future);
        }
    }

    /** Removes games nobody has touched for a long time and cancels their pending tasks. */
    private void removeIdleGames() {
        Instant now = clock.instant();
        liveGames.entrySet().removeIf(entry -> {
            LiveGame live = entry.getValue();
            boolean idle = Duration.between(live.lastTouchedAt, now).toMillis() > IDLE_GAME_LIMIT_MILLIS;
            if (idle) {
                synchronized (live) {
                    live.pendingTasks.forEach(task -> task.cancel(false));
                }
            }
            return idle;
        });
    }
}
