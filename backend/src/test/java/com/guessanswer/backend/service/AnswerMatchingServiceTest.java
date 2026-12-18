package com.guessanswer.backend.service;

import com.guessanswer.backend.domain.Answer;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AnswerMatchingServiceTest {

    private final AnswerMatchingService matchingService = new AnswerMatchingService();

    private final Answer diwali = new Answer("Diwali", 40, Set.of("deepavali", "dipawali"));
    private final Answer holi = new Answer("Holi", 25, Set.of());
    private final Answer ganesh = new Answer("Ganesh Chaturthi", 10, Set.of("vinayaka chavithi"));
    private final Answer tea = new Answer("Tea", 30, Set.of("chai"));
    private final List<Answer> allAnswers = List.of(diwali, holi, ganesh, tea);

    @Test
    void exactMatchIgnoresCaseAndExtraSpaces() {
        assertEquals(Optional.of(diwali), matchingService.findMatch("  DIWALI ", allAnswers));
    }

    @Test
    void punctuationIsIgnored() {
        assertEquals(Optional.of(diwali), matchingService.findMatch("Diwali!!!", allAnswers));
    }

    @Test
    void aliasCountsAsTheSameAnswer() {
        assertEquals(Optional.of(diwali), matchingService.findMatch("Dipawali", allAnswers));
        assertEquals(Optional.of(tea), matchingService.findMatch("chai", allAnswers));
    }

    @Test
    void smallTypoIsForgiven() {
        assertEquals(Optional.of(diwali), matchingService.findMatch("diwalli", allAnswers));
    }

    @Test
    void longAnswersAllowTwoTypos() {
        assertEquals(Optional.of(ganesh), matchingService.findMatch("ganesh chaturthy", allAnswers));
    }

    @Test
    void guessContainingTheAnswerAsAWholeWordMatches() {
        assertEquals(Optional.of(diwali), matchingService.findMatch("the festival of diwali", allAnswers));
    }

    @Test
    void partialGuessMatchesLongerAnswer() {
        assertEquals(Optional.of(ganesh), matchingService.findMatch("ganesh", allAnswers));
    }

    @Test
    void shortAnswersMustBeSpelledExactly() {
        assertTrue(matchingService.findMatch("tee", allAnswers).isEmpty());
    }

    @Test
    void unrelatedGuessDoesNotMatch() {
        assertTrue(matchingService.findMatch("christmas", allAnswers).isEmpty());
    }

    @Test
    void blankGuessDoesNotMatch() {
        assertTrue(matchingService.findMatch("   ", allAnswers).isEmpty());
        assertTrue(matchingService.findMatch(null, allAnswers).isEmpty());
    }

    @Test
    void alreadyClaimedAnswerIsNotMatchedAgain() {
        // The game engine passes only unclaimed answers, so a claimed one must not match.
        List<Answer> withoutDiwali = List.of(holi, ganesh, tea);
        assertTrue(matchingService.findMatch("diwali", withoutDiwali).isEmpty());
    }
}
