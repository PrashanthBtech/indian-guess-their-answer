package com.guessanswer.backend.game;

import com.guessanswer.backend.domain.Answer;
import com.guessanswer.backend.domain.Question;
import com.guessanswer.backend.service.AnswerMatchingService;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * The state and rules of ONE match between two players (human vs human, or human vs bot).
 *
 * This class knows nothing about WebSockets, HTTP or databases. Network code only calls
 * claimAnswer() / startNextQuestion() and sends snapshot() to the players.
 *
 * Thread safety: every public method is synchronized on this session. Two players can
 * submit the same answer at the same moment and exactly one of them wins the claim,
 * because the check-then-claim step cannot be interleaved. Different sessions are
 * independent, so one lock per session costs nothing.
 *
 * Time is read from an injected Clock so tests can move time without sleeping.
 */
public class GameSession {

    private final String sessionId;
    private final List<String> playerIds;
    private final List<Question> questions;
    private final GameConfig config;
    private final AnswerMatchingService matchingService;
    private final Clock clock;

    private final Map<String, Integer> scores = new LinkedHashMap<>();
    // Answers claimed on the CURRENT question (Answer uses identity equality, so no ids needed).
    private final Map<Answer, String> claimedBy = new LinkedHashMap<>();

    private GameStatus status = GameStatus.NOT_STARTED;
    private int currentQuestionIndex = -1;
    private Instant questionEndsAt;

    public GameSession(String sessionId,
                       List<String> playerIds,
                       List<Question> questions,
                       GameConfig config,
                       AnswerMatchingService matchingService,
                       Clock clock) {
        if (playerIds.size() != 2 || playerIds.get(0).equals(playerIds.get(1))) {
            throw new IllegalArgumentException("A match needs exactly two different players");
        }
        if (questions.size() != config.totalQuestions()) {
            throw new IllegalArgumentException("Expected " + config.totalQuestions()
                    + " questions but got " + questions.size());
        }
        this.sessionId = sessionId;
        this.playerIds = List.copyOf(playerIds);
        this.questions = List.copyOf(questions);
        this.config = config;
        this.matchingService = matchingService;
        this.clock = clock;
        this.playerIds.forEach(playerId -> scores.put(playerId, 0));
    }

    /**
     * Starts the first question, or the next one after a question is over.
     * When the last question is over this moves the match to FINISHED.
     */
    public synchronized void startNextQuestion() {
        refreshStatus();
        if (status != GameStatus.NOT_STARTED && status != GameStatus.QUESTION_OVER) {
            throw new IllegalStateException("Cannot start next question while status is " + status);
        }

        if (currentQuestionIndex + 1 >= questions.size()) {
            status = GameStatus.FINISHED;
            return;
        }
        currentQuestionIndex++;
        claimedBy.clear();
        questionEndsAt = clock.instant().plusSeconds(config.secondsPerQuestion());
        status = GameStatus.QUESTION_ACTIVE;
    }

    /**
     * A player submits a guess. First claim wins: once an answer is claimed it is locked,
     * and the same guess from the other player returns ALREADY_CLAIMED with no points.
     */
    public synchronized ClaimResult claimAnswer(String playerId, String guess) {
        if (!scores.containsKey(playerId)) {
            throw new IllegalArgumentException("Unknown player: " + playerId);
        }
        refreshStatus();
        if (status != GameStatus.QUESTION_ACTIVE) {
            return ClaimResult.notActive();
        }

        List<Answer> allAnswers = currentQuestion().getAnswers();
        List<Answer> unclaimedAnswers = new ArrayList<>();
        for (Answer answer : allAnswers) {
            if (!claimedBy.containsKey(answer)) {
                unclaimedAnswers.add(answer);
            }
        }

        Optional<Answer> freshMatch = matchingService.findMatch(guess, unclaimedAnswers);
        if (freshMatch.isPresent()) {
            Answer answer = freshMatch.get();
            int pointsAwarded = answer.getPoints() * currentMultiplier();
            claimedBy.put(answer, playerId);
            scores.merge(playerId, pointsAwarded, Integer::sum);
            refreshStatus(); // last answer claimed ends the question immediately
            return ClaimResult.claimed(answer, pointsAwarded, playerId);
        }

        // Nothing free matched. Tell the player if they hit an answer that is already taken.
        Optional<Answer> takenMatch = matchingService.findMatch(guess, claimedBy.keySet());
        return takenMatch
                .map(answer -> ClaimResult.alreadyClaimed(answer, claimedBy.get(answer)))
                .orElseGet(ClaimResult::noMatch);
    }

    /** Builds the view both players see. Hidden answers carry no text or points. */
    public synchronized GameSnapshot snapshot() {
        refreshStatus();

        if (currentQuestionIndex < 0) {
            return new GameSnapshot(sessionId, status, 0, config.rounds(), 0,
                    config.questionsPerRound(), 0, null, null, 0,
                    List.of(), Map.copyOf(scores), List.of());
        }

        Question question = currentQuestion();
        boolean revealEverything = status != GameStatus.QUESTION_ACTIVE;
        int multiplier = currentMultiplier();

        List<BoardEntry> board = new ArrayList<>();
        List<Answer> answers = question.getAnswers();
        for (int index = 0; index < answers.size(); index++) {
            Answer answer = answers.get(index);
            String claimer = claimedBy.get(answer);
            boolean revealed = revealEverything || claimer != null;
            board.add(new BoardEntry(
                    index + 1,
                    revealed,
                    revealed ? answer.getAnswerText() : null,
                    revealed ? answer.getPoints() * multiplier : null,
                    claimer));
        }

        return new GameSnapshot(sessionId, status, currentRoundNumber(), config.rounds(),
                questionNumberInRound(), config.questionsPerRound(), multiplier,
                question.getCategory(), question.getQuestionText(), secondsRemaining(),
                board, new LinkedHashMap<>(scores),
                status == GameStatus.FINISHED ? winnerIds() : List.of());
    }

    /** The question being played (or just played). Bots read this to plan their guesses. */
    public synchronized Optional<Question> activeQuestion() {
        refreshStatus();
        if (status == GameStatus.QUESTION_ACTIVE) {
            return Optional.of(currentQuestion());
        }
        return Optional.empty();
    }

    public synchronized GameStatus getStatus() {
        refreshStatus();
        return status;
    }

    /** Highest scorer. Two ids means a tie. Empty until the match is FINISHED. */
    public synchronized List<String> getWinnerIds() {
        refreshStatus();
        return status == GameStatus.FINISHED ? winnerIds() : List.of();
    }

    public String getSessionId() {
        return sessionId;
    }

    public List<String> getPlayerIds() {
        return playerIds;
    }

    public GameConfig getConfig() {
        return config;
    }

    // ---- internal helpers (always called while holding the lock) ----

    /**
     * Ends the live question when time ran out or every answer is claimed.
     * Called at the start of every public method, so no background timer is needed.
     */
    private void refreshStatus() {
        if (status != GameStatus.QUESTION_ACTIVE) {
            return;
        }
        boolean timeIsUp = !clock.instant().isBefore(questionEndsAt);
        boolean boardIsComplete = claimedBy.size() == currentQuestion().getAnswers().size();
        if (timeIsUp || boardIsComplete) {
            status = GameStatus.QUESTION_OVER;
        }
    }

    private Question currentQuestion() {
        return questions.get(currentQuestionIndex);
    }

    private int currentRoundNumber() {
        return currentQuestionIndex / config.questionsPerRound() + 1;
    }

    private int questionNumberInRound() {
        return currentQuestionIndex % config.questionsPerRound() + 1;
    }

    private int currentMultiplier() {
        return config.multiplierForRound(currentRoundNumber());
    }

    private long secondsRemaining() {
        if (status != GameStatus.QUESTION_ACTIVE) {
            return 0;
        }
        long millisLeft = Duration.between(clock.instant(), questionEndsAt).toMillis();
        return Math.max(0, (millisLeft + 999) / 1000); // round up so the UI never shows 0 while still live
    }

    private List<String> winnerIds() {
        int topScore = scores.values().stream().mapToInt(Integer::intValue).max().orElse(0);
        return scores.entrySet().stream()
                .filter(entry -> entry.getValue() == topScore)
                .map(Map.Entry::getKey)
                .toList();
    }
}
