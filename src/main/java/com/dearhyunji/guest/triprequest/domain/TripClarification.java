package com.dearhyunji.guest.triprequest.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;

@Embeddable
public class TripClarification {

    public static final int MAX_QUOTE_LENGTH = 100;
    public static final int MAX_QUESTION_LENGTH = 100;
    public static final int MAX_ANSWER_LENGTH = 30;

    @Column(name = "quote", nullable = false, length = MAX_QUOTE_LENGTH)
    private String quote;

    @Column(name = "question", nullable = false, length = MAX_QUESTION_LENGTH)
    private String question;

    @Column(name = "answer", nullable = false, length = MAX_ANSWER_LENGTH)
    private String answer;

    protected TripClarification() {
    }

    public TripClarification(String quote, String question, String answer) {
        this.quote = quote;
        this.question = question;
        this.answer = answer;
    }

    public String getQuote() {
        return quote;
    }

    public String getQuestion() {
        return question;
    }

    public String getAnswer() {
        return answer;
    }
}
