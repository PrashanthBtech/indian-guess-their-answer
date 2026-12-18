package com.guessanswer.backend.game;

import com.guessanswer.backend.domain.Question;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.random.RandomGenerator;

/** Picks the questions for one match: random, no repeats. */
public final class QuestionPicker {

    private QuestionPicker() {
    }

    public static List<Question> pickRandom(List<Question> questionPool, int count, RandomGenerator random) {
        if (questionPool.size() < count) {
            throw new IllegalArgumentException("Question bank has " + questionPool.size()
                    + " questions but the match needs " + count);
        }
        List<Question> shuffled = new ArrayList<>(questionPool);
        Collections.shuffle(shuffled, random);
        return new ArrayList<>(shuffled.subList(0, count));
    }
}
