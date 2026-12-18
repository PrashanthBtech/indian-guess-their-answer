package com.guessanswer.backend.game;

/** A guess the bot will type, and how long after the question starts it types it. */
public record PlannedGuess(long delayMillis, String guessText) {
}
