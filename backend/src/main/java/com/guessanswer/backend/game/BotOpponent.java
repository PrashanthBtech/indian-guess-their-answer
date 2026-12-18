package com.guessanswer.backend.game;

import com.guessanswer.backend.domain.Answer;
import com.guessanswer.backend.domain.Question;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.random.RandomGenerator;

/**
 * Computer opponent. It only PLANS guesses; it never touches the session or a timer.
 * A small scheduler (added with the bot-mode API) waits for each delay and then calls
 * session.claimAnswer(botPlayerId, guessText), exactly like a human would.
 * That keeps the engine identical for bot games and human games, and keeps this class
 * trivial to test with a seeded random generator.
 */
public class BotOpponent {

    // Stop planning guesses that would land too close to the end of the question.
    private static final long SAFETY_MARGIN_MILLIS = 500;

    private final String botPlayerId;
    private final BotDifficulty difficulty;
    private final RandomGenerator random;

    public BotOpponent(String botPlayerId, BotDifficulty difficulty, RandomGenerator random) {
        this.botPlayerId = botPlayerId;
        this.difficulty = difficulty;
        this.random = random;
    }

    /**
     * Decides which answers the bot "knows" for this question and when it will type them.
     * Popular answers are more likely to be known than rare ones, like a real player.
     *
     * @param questionDurationMillis total time the question lasts
     * @return guesses sorted by delay, earliest first
     */
    public List<PlannedGuess> planGuesses(Question question, long questionDurationMillis) {
        int topPoints = question.getAnswers().stream().mapToInt(Answer::getPoints).max().orElse(1);
        List<PlannedGuess> plan = new ArrayList<>();

        for (Answer answer : question.getAnswers()) {
            double popularity = (double) answer.getPoints() / topPoints; // 0..1
            double knowChance = difficulty.getBaseKnowChance() * (0.5 + 0.5 * popularity);
            if (random.nextDouble() >= knowChance) {
                continue;
            }

            long delay = random.nextLong(difficulty.getMinDelayMillis(), difficulty.getMaxDelayMillis() + 1);
            if (delay < questionDurationMillis - SAFETY_MARGIN_MILLIS) {
                plan.add(new PlannedGuess(delay, answer.getAnswerText()));
            }
        }

        plan.sort(Comparator.comparingLong(PlannedGuess::delayMillis));
        return plan;
    }

    public String getBotPlayerId() {
        return botPlayerId;
    }
}
