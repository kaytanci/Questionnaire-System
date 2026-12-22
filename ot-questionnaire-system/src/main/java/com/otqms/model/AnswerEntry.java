package com.otqms.model;

import java.time.LocalDateTime;

/** A saved answer to one question in an assessment. */
public class AnswerEntry {
    private Long id;
    private String assessmentId;
    private Long questionId;
    private int questionNumber;
    private String answerText;
    private LocalDateTime answeredAt;

    public AnswerEntry() {
    }

    public AnswerEntry(Long id, String assessmentId, Long questionId, int questionNumber, String answerText,
                       LocalDateTime answeredAt) {
        this.id = id;
        this.assessmentId = assessmentId;
        this.questionId = questionId;
        this.questionNumber = questionNumber;
        this.answerText = answerText;
        this.answeredAt = answeredAt;
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getAssessmentId() { return assessmentId; }
    public void setAssessmentId(String assessmentId) { this.assessmentId = assessmentId; }
    public Long getQuestionId() { return questionId; }
    public void setQuestionId(Long questionId) { this.questionId = questionId; }
    public int getQuestionNumber() { return questionNumber; }
    public void setQuestionNumber(int questionNumber) { this.questionNumber = questionNumber; }
    public String getAnswerText() { return answerText; }
    public void setAnswerText(String answerText) { this.answerText = answerText; }
    public LocalDateTime getAnsweredAt() { return answeredAt; }
    public void setAnsweredAt(LocalDateTime answeredAt) { this.answeredAt = answeredAt; }
}
