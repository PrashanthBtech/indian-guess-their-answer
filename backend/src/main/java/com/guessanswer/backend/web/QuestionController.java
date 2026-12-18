package com.guessanswer.backend.web;

import com.guessanswer.backend.domain.Answer;
import com.guessanswer.backend.domain.Question;
import com.guessanswer.backend.repository.QuestionRepository;
import com.guessanswer.backend.service.AnswerMatchingService;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Optional;

/**
 * Temporary developer endpoints to try the question bank and matching in a browser.
 * The real game flow (rounds, bot, rooms) replaces these in the next steps.
 */
@RestController
@RequestMapping("/api/questions")
public class QuestionController {

    // What the player is allowed to see: never the answers themselves.
    public record QuestionView(Long id, String question, String category, int answerCount) {
    }

    public record GuessResult(boolean matched, String answer, int points) {
    }

    private final QuestionRepository questionRepository;
    private final AnswerMatchingService answerMatchingService;

    public QuestionController(QuestionRepository questionRepository,
                              AnswerMatchingService answerMatchingService) {
        this.questionRepository = questionRepository;
        this.answerMatchingService = answerMatchingService;
    }

    @GetMapping
    public List<QuestionView> listQuestions() {
        return questionRepository.findAll().stream()
                .map(q -> new QuestionView(q.getId(), q.getQuestionText(),
                        q.getCategory(), q.getAnswers().size()))
                .toList();
    }

    @GetMapping("/{questionId}/check")
    public GuessResult checkGuess(@PathVariable Long questionId, @RequestParam String guess) {
        Question question = questionRepository.findById(questionId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Question not found"));

        Optional<Answer> match = answerMatchingService.findMatch(guess, question.getAnswers());
        return match
                .map(a -> new GuessResult(true, a.getAnswerText(), a.getPoints()))
                .orElse(new GuessResult(false, null, 0));
    }
}
