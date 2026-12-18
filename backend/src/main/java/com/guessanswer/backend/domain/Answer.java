package com.guessanswer.backend.domain;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * One ranked survey answer, for example "Diwali" worth 38 points.
 * Aliases are other spellings or names that should also count as this answer
 * (for example "deepavali" or "dipawali").
 */
@Entity
@Table(name = "answers")
public class Answer {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "question_id")
    private Question question;

    @Column(nullable = false, length = 150)
    private String answerText;

    @Column(nullable = false)
    private int points;

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "answer_aliases", joinColumns = @JoinColumn(name = "answer_id"))
    @Column(name = "alias", length = 150)
    private Set<String> aliases = new HashSet<>();

    protected Answer() {
    }

    public Answer(String answerText, int points, Set<String> aliases) {
        this.answerText = answerText;
        this.points = points;
        if (aliases != null) {
            this.aliases.addAll(aliases);
        }
    }

    /** Every text that should be accepted for this answer: the main text plus all aliases. */
    public List<String> getAcceptedForms() {
        List<String> acceptedForms = new ArrayList<>();
        acceptedForms.add(answerText);
        acceptedForms.addAll(aliases);
        return acceptedForms;
    }

    // Package-private: only Question.addAnswer() should link the two sides.
    void setQuestion(Question question) {
        this.question = question;
    }

    public Long getId() {
        return id;
    }

    public String getAnswerText() {
        return answerText;
    }

    public int getPoints() {
        return points;
    }

    public Set<String> getAliases() {
        return aliases;
    }
}
