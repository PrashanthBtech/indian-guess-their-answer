package com.guessanswer.backend.game;

import com.guessanswer.backend.domain.Answer;
import com.guessanswer.backend.domain.Question;
import com.guessanswer.backend.service.AnswerMatchingService;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Random;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BotOpponentTest {

    private static final long QUESTION_DURATION_MILLIS = 20_000;

    private Question sampleQuestion() {
        Question question = new Question("Name a street food", "Food");
        question.addAnswer(new Answer("Pani puri", 40, Set.of("golgappa")));
        question.addAnswer(new Answer("Samosa", 25, Set.of()));
        question.addAnswer(new Answer("Vada pav", 20, Set.of()));
        question.addAnswer(new Answer("Chaat", 10, Set.of()));
        question.addAnswer(new Answer("Momos", 5, Set.of()));
        return question;
    }

    private int totalGuessesOver200Questions(BotDifficulty difficulty) {
        BotOpponent bot = new BotOpponent("bot", difficulty, new Random(42)); // fixed seed = repeatable
        int total = 0;
        for (int round = 0; round < 200; round++) {
            total += bot.planGuesses(sampleQuestion(), QUESTION_DURATION_MILLIS).size();
        }
        return total;
    }

    @Test
    void harderBotsKnowMoreAnswers() {
        int easy = totalGuessesOver200Questions(BotDifficulty.EASY);
        int medium = totalGuessesOver200Questions(BotDifficulty.MEDIUM);
        int hard = totalGuessesOver200Questions(BotDifficulty.HARD);

        assertTrue(easy < medium, "easy " + easy + " should be below medium " + medium);
        assertTrue(medium < hard, "medium " + medium + " should be below hard " + hard);
    }

    @Test
    void guessesAreSortedAndArriveBeforeTheQuestionEnds() {
        BotOpponent bot = new BotOpponent("bot", BotDifficulty.HARD, new Random(7));
        for (int round = 0; round < 100; round++) {
            List<PlannedGuess> plan = bot.planGuesses(sampleQuestion(), QUESTION_DURATION_MILLIS);
            long previousDelay = 0;
            for (PlannedGuess guess : plan) {
                assertTrue(guess.delayMillis() >= previousDelay);
                assertTrue(guess.delayMillis() >= BotDifficulty.HARD.getMinDelayMillis());
                assertTrue(guess.delayMillis() < QUESTION_DURATION_MILLIS);
                previousDelay = guess.delayMillis();
            }
        }
    }

    @Test
    void everyPlannedGuessCanActuallyBeClaimed() {
        AnswerMatchingService matchingService = new AnswerMatchingService();
        Question question = sampleQuestion();
        BotOpponent bot = new BotOpponent("bot", BotDifficulty.HARD, new Random(1));

        for (int round = 0; round < 50; round++) {
            for (PlannedGuess guess : bot.planGuesses(question, QUESTION_DURATION_MILLIS)) {
                assertTrue(matchingService.findMatch(guess.guessText(), question.getAnswers()).isPresent(),
                        "bot typed something that matches no answer: " + guess.guessText());
            }
        }
    }

    @Test
    void shortQuestionsDropGuessesThatWouldComeTooLate() {
        BotOpponent bot = new BotOpponent("bot", BotDifficulty.EASY, new Random(3));
        for (int round = 0; round < 50; round++) {
            // Easy bot's fastest answer is 4s, so a 3s question leaves no time for any guess.
            assertEquals(0, bot.planGuesses(sampleQuestion(), 3_000).size());
        }
    }

    @Test
    void questionPickerReturnsDistinctQuestions() {
        List<Question> pool = new java.util.ArrayList<>();
        for (int index = 0; index < 15; index++) {
            pool.add(new Question("Q" + index, "Cat"));
        }
        List<Question> picked = QuestionPicker.pickRandom(pool, 9, new Random(5));

        assertEquals(9, picked.size());
        assertEquals(9, Set.copyOf(picked).size());
    }
}
