package com.guessanswer.backend.game;

public enum ClaimStatus {
    /** The guess matched an unclaimed answer and the player got the points. */
    CLAIMED,
    /** The guess matched an answer that someone already claimed. No points. */
    ALREADY_CLAIMED,
    /** The guess matched no answer on the board. */
    NO_MATCH,
    /** No question is live right now (not started, over, or time ran out). */
    NOT_ACTIVE
}
