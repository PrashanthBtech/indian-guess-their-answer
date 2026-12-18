package com.guessanswer.backend.game;

import java.util.List;

/**
 * Rules of one match: how many rounds, how many questions per round,
 * how long each question lasts, and the points multiplier of each round.
 */
public record GameConfig(int rounds,
                         int questionsPerRound,
                         int secondsPerQuestion,
                         List<Integer> roundMultipliers) {

    public GameConfig {
        if (rounds < 1 || questionsPerRound < 1 || secondsPerQuestion < 1) {
            throw new IllegalArgumentException("rounds, questionsPerRound and secondsPerQuestion must be positive");
        }
        if (roundMultipliers.size() != rounds) {
            throw new IllegalArgumentException("Need exactly one multiplier per round");
        }
        roundMultipliers = List.copyOf(roundMultipliers);
    }

    /** The standard match: 3 rounds x 3 questions, 20 seconds each, multipliers x1, x2, x3. */
    public static GameConfig standard() {
        return new GameConfig(3, 3, 20, List.of(1, 2, 3));
    }

    public int totalQuestions() {
        return rounds * questionsPerRound;
    }

    /** Round numbers start at 1. */
    public int multiplierForRound(int roundNumber) {
        return roundMultipliers.get(roundNumber - 1);
    }
}
