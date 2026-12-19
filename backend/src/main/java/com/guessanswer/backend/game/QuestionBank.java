package com.guessanswer.backend.game;

import com.guessanswer.backend.domain.Question;

import java.util.List;

/**
 * Where the game gets its questions from. The real one reads the database;
 * tests plug in a plain list, so the game service never needs a database to be tested.
 */
public interface QuestionBank {

    List<Question> allQuestions();
}
