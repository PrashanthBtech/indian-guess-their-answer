package com.guessanswer.backend.game;

/**
 * How well and how fast the bot plays.
 *
 * @param baseKnowChance chance the bot knows the MOST popular answer (rarer answers are less likely)
 * @param minDelayMillis fastest the bot answers after the question starts
 * @param maxDelayMillis slowest the bot answers
 */
public enum BotDifficulty {
    EASY(0.50, 4_000, 14_000),
    MEDIUM(0.70, 2_500, 11_000),
    HARD(0.90, 1_500, 8_000);

    private final double baseKnowChance;
    private final long minDelayMillis;
    private final long maxDelayMillis;

    BotDifficulty(double baseKnowChance, long minDelayMillis, long maxDelayMillis) {
        this.baseKnowChance = baseKnowChance;
        this.minDelayMillis = minDelayMillis;
        this.maxDelayMillis = maxDelayMillis;
    }

    public double getBaseKnowChance() {
        return baseKnowChance;
    }

    public long getMinDelayMillis() {
        return minDelayMillis;
    }

    public long getMaxDelayMillis() {
        return maxDelayMillis;
    }
}
