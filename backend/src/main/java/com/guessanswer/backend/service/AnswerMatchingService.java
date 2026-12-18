package com.guessanswer.backend.service;

import com.guessanswer.backend.domain.Answer;
import org.springframework.stereotype.Service;

import java.util.Collection;
import java.util.Locale;
import java.util.Optional;

/**
 * Decides which survey answer (if any) a player's typed guess refers to.
 *
 * Matching goes from strictest to loosest, and the closest match wins:
 *   1. exact match                      "diwali"          -> Diwali
 *   2. guess contains the answer        "the diwali"      -> Diwali
 *   3. answer contains the guess        "ganesh"          -> Ganesh Chaturthi
 *   4. small typo (edit distance)       "diwalli"         -> Diwali
 *
 * This class has no database access on purpose, so it is easy to unit-test
 * and the game engine can pass in only the answers that are still unclaimed.
 */
@Service
public class AnswerMatchingService {

    // Lower score = closer match. Used to pick the best candidate.
    private static final int SCORE_EXACT = 0;
    private static final int SCORE_GUESS_CONTAINS_ANSWER = 1;
    private static final int SCORE_ANSWER_CONTAINS_GUESS = 2;
    private static final int SCORE_FUZZY_BASE = 2; // plus the number of typos

    private static final int MIN_LENGTH_FOR_WORD_CONTAINMENT = 3;
    private static final int MIN_LENGTH_FOR_PARTIAL_GUESS = 4;
    private static final int NO_MATCH = -1;

    /**
     * Finds the best matching answer among the given candidates.
     *
     * @param playerGuess      raw text typed by the player
     * @param candidateAnswers answers the player is still allowed to claim
     * @return the matched answer, or empty if nothing is close enough
     */
    public Optional<Answer> findMatch(String playerGuess, Collection<Answer> candidateAnswers) {
        String normalizedGuess = normalize(playerGuess);
        if (normalizedGuess.isEmpty()) {
            return Optional.empty();
        }

        Answer bestAnswer = null;
        int bestScore = Integer.MAX_VALUE;

        for (Answer candidate : candidateAnswers) {
            for (String acceptedForm : candidate.getAcceptedForms()) {
                int score = scoreMatch(normalizedGuess, normalize(acceptedForm));
                if (score != NO_MATCH && score < bestScore) {
                    bestScore = score;
                    bestAnswer = candidate;
                }
            }
        }
        return Optional.ofNullable(bestAnswer);
    }

    /** Returns how close the guess is to one accepted form, or NO_MATCH. */
    private int scoreMatch(String guess, String acceptedForm) {
        if (acceptedForm.isEmpty()) {
            return NO_MATCH;
        }
        if (guess.equals(acceptedForm)) {
            return SCORE_EXACT;
        }
        if (acceptedForm.length() >= MIN_LENGTH_FOR_WORD_CONTAINMENT
                && containsWholeWords(guess, acceptedForm)) {
            return SCORE_GUESS_CONTAINS_ANSWER;
        }
        if (guess.length() >= MIN_LENGTH_FOR_PARTIAL_GUESS
                && containsWholeWords(acceptedForm, guess)) {
            return SCORE_ANSWER_CONTAINS_GUESS;
        }

        int allowedTypos = allowedTypoCount(acceptedForm.length());
        if (allowedTypos == 0 || Math.abs(guess.length() - acceptedForm.length()) > allowedTypos) {
            return NO_MATCH; // cheap length check first, skips the expensive comparison
        }
        int typoCount = editDistance(guess, acceptedForm);
        return typoCount <= allowedTypos ? SCORE_FUZZY_BASE + typoCount : NO_MATCH;
    }

    /** Short words must be spelled exactly, long words may have a couple of typos. */
    private int allowedTypoCount(int answerLength) {
        if (answerLength <= 3) {
            return 0;
        }
        if (answerLength <= 6) {
            return 1;
        }
        return 2;
    }

    /**
     * Lowercases, removes punctuation and collapses spaces.
     * Letters and combining marks of every script are kept, so Hindi and Telugu
     * text survives later when we add regional packs.
     */
    String normalize(String rawText) {
        if (rawText == null) {
            return "";
        }
        return rawText.toLowerCase(Locale.ROOT)
                .replaceAll("[^\\p{L}\\p{M}\\p{N}\\s]", " ")
                .replaceAll("\\s+", " ")
                .trim();
    }

    /** True if 'inner' appears inside 'outer' as whole words (not inside another word). */
    private boolean containsWholeWords(String outer, String inner) {
        return (" " + outer + " ").contains(" " + inner + " ");
    }

    /** Classic Levenshtein distance: the minimum single-character edits to turn a into b. */
    private int editDistance(String a, String b) {
        int[] previousRow = new int[b.length() + 1];
        int[] currentRow = new int[b.length() + 1];

        for (int j = 0; j <= b.length(); j++) {
            previousRow[j] = j;
        }
        for (int i = 1; i <= a.length(); i++) {
            currentRow[0] = i;
            for (int j = 1; j <= b.length(); j++) {
                int substitutionCost = a.charAt(i - 1) == b.charAt(j - 1) ? 0 : 1;
                currentRow[j] = Math.min(
                        Math.min(currentRow[j - 1] + 1, previousRow[j] + 1),
                        previousRow[j - 1] + substitutionCost);
            }
            int[] swap = previousRow;
            previousRow = currentRow;
            currentRow = swap;
        }
        return previousRow[b.length()];
    }
}
