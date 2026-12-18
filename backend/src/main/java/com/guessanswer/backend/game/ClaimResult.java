package com.guessanswer.backend.game;

import com.guessanswer.backend.domain.Answer;

/**
 * Outcome of one guess.
 *
 * @param status        what happened
 * @param answer        the matched answer (CLAIMED and ALREADY_CLAIMED only, otherwise null)
 * @param pointsAwarded points added to the player's score (0 unless CLAIMED)
 * @param claimedBy     who owns the answer (the claimer, or the earlier claimer for ALREADY_CLAIMED)
 */
public record ClaimResult(ClaimStatus status, Answer answer, int pointsAwarded, String claimedBy) {

    static ClaimResult claimed(Answer answer, int pointsAwarded, String playerId) {
        return new ClaimResult(ClaimStatus.CLAIMED, answer, pointsAwarded, playerId);
    }

    static ClaimResult alreadyClaimed(Answer answer, String earlierClaimerId) {
        return new ClaimResult(ClaimStatus.ALREADY_CLAIMED, answer, 0, earlierClaimerId);
    }

    static ClaimResult noMatch() {
        return new ClaimResult(ClaimStatus.NO_MATCH, null, 0, null);
    }

    static ClaimResult notActive() {
        return new ClaimResult(ClaimStatus.NOT_ACTIVE, null, 0, null);
    }
}
