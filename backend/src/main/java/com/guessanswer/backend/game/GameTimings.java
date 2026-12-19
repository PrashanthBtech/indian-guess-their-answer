package com.guessanswer.backend.game;

/**
 * Pauses between game phases.
 *
 * @param getReadyMillis    wait before the very first question ("Get ready...")
 * @param revealPauseMillis how long the full board stays on screen after a question ends
 */
public record GameTimings(long getReadyMillis, long revealPauseMillis) {
}
