package com.guessanswer.backend.game;

/**
 * One slot on the answer board as the players see it.
 * Hidden slots carry no text and no points, so nothing leaks to the client.
 *
 * @param rank              1 = most popular answer
 * @param revealed          true once claimed, or when the question is over
 * @param answerText        null while hidden
 * @param points            points with the round multiplier applied, null while hidden
 * @param claimedByPlayerId null if nobody claimed it
 */
public record BoardEntry(int rank, boolean revealed, String answerText, Integer points, String claimedByPlayerId) {
}
