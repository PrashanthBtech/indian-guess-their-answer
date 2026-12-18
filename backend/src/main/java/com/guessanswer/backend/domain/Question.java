package com.guessanswer.backend.domain;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;

import java.util.ArrayList;
import java.util.List;

/**
 * One survey question, for example "Name a famous Indian festival".
 * Each question owns a ranked list of answers (highest points first).
 */
@Entity
@Table(name = "questions")
public class Question {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 300)
    private String questionText;

    // Used later to build themed packs (Festivals, Food, Cricket, ...)
    @Column(nullable = false, length = 60)
    private String category;

    // Eager on purpose: a question is useless without its answers,
    // and the whole question bank is small.
    @OneToMany(mappedBy = "question", cascade = CascadeType.ALL,
            orphanRemoval = true, fetch = FetchType.EAGER)
    @OrderBy("points DESC")
    private List<Answer> answers = new ArrayList<>();

    // JPA needs an empty constructor. Protected so normal code can't use it by mistake.
    protected Question() {
    }

    public Question(String questionText, String category) {
        this.questionText = questionText;
        this.category = category;
    }

    /** Adds an answer and links it back to this question in one step. */
    public void addAnswer(Answer answer) {
        answers.add(answer);
        answer.setQuestion(this);
    }

    public Long getId() {
        return id;
    }

    public String getQuestionText() {
        return questionText;
    }

    public String getCategory() {
        return category;
    }

    public List<Answer> getAnswers() {
        return answers;
    }
}
