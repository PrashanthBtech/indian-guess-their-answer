package com.guessanswer.backend.service;

import com.guessanswer.backend.domain.Answer;
import com.guessanswer.backend.domain.Question;
import com.guessanswer.backend.repository.QuestionRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.json.JsonParserFactory;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Fills the database from seed/questions.json when the app starts.
 * H2 is in-memory for now, so this runs on every start.
 * It skips itself if questions already exist (useful once we move to a real database).
 */
@Component
public class QuestionSeedLoader implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(QuestionSeedLoader.class);
    private static final String SEED_FILE = "seed/questions.json";

    private final QuestionRepository questionRepository;

    public QuestionSeedLoader(QuestionRepository questionRepository) {
        this.questionRepository = questionRepository;
    }

    @Override
    public void run(ApplicationArguments args) throws Exception {
        if (questionRepository.count() > 0) {
            log.info("Questions already in database, skipping seed.");
            return;
        }

        String json = new String(
                new ClassPathResource(SEED_FILE).getInputStream().readAllBytes(),
                StandardCharsets.UTF_8);
        List<Object> rawQuestions = JsonParserFactory.getJsonParser().parseList(json);

        for (Object rawQuestion : rawQuestions) {
            questionRepository.save(buildQuestion(asMap(rawQuestion)));
        }
        log.info("Seeded {} questions from {}", questionRepository.count(), SEED_FILE);
    }

    private Question buildQuestion(Map<String, Object> questionData) {
        Question question = new Question(
                (String) questionData.get("question"),
                (String) questionData.get("category"));

        for (Object rawAnswer : asList(questionData.get("answers"))) {
            Map<String, Object> answerData = asMap(rawAnswer);
            Set<String> aliases = new HashSet<>();
            for (Object alias : asList(answerData.get("aliases"))) {
                aliases.add((String) alias);
            }
            int points = ((Number) answerData.get("points")).intValue();
            question.addAnswer(new Answer((String) answerData.get("text"), points, aliases));
        }
        return question;
    }

    // The JSON parser hands back plain Maps and Lists, so these two helpers hide the casts.
    @SuppressWarnings("unchecked")
    private Map<String, Object> asMap(Object value) {
        return (Map<String, Object>) value;
    }

    @SuppressWarnings("unchecked")
    private List<Object> asList(Object value) {
        return value == null ? List.of() : (List<Object>) value;
    }
}
