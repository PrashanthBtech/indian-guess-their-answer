package com.guessanswer.backend.game;

import com.guessanswer.backend.domain.Question;
import com.guessanswer.backend.repository.QuestionRepository;
import org.springframework.stereotype.Component;

import java.util.List;

/** Question bank backed by the database (seeded from questions.json at startup). */
@Component
public class JpaQuestionBank implements QuestionBank {

    private final QuestionRepository questionRepository;

    public JpaQuestionBank(QuestionRepository questionRepository) {
        this.questionRepository = questionRepository;
    }

    @Override
    public List<Question> allQuestions() {
        return questionRepository.findAll();
    }
}
