package com.otqms.model.exchange;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/** JSON package used to return answers for an assessment. */
public class ResponseExportPackage {
    private String assessmentId;
    private LocalDateTime submittedAt;
    private List<Answer> answers = new ArrayList<>();

    public ResponseExportPackage() {
    }

    public ResponseExportPackage(String assessmentId, LocalDateTime submittedAt, List<Answer> answers) {
        this.assessmentId = assessmentId;
        this.submittedAt = submittedAt;
        setAnswers(answers);
    }

    public String getAssessmentId() { return assessmentId; }
    public void setAssessmentId(String assessmentId) { this.assessmentId = assessmentId; }
    public LocalDateTime getSubmittedAt() { return submittedAt; }
    public void setSubmittedAt(LocalDateTime submittedAt) { this.submittedAt = submittedAt; }
    public List<Answer> getAnswers() { return answers; }
    public void setAnswers(List<Answer> answers) {
        this.answers = answers == null ? new ArrayList<>() : new ArrayList<>(answers);
    }

    /** An answer in the exported response. */
    public static class Answer {
        private int questionNumber;
        private String answerText;

        public Answer() {
        }

        public Answer(int questionNumber, String answerText) {
            this.questionNumber = questionNumber;
            this.answerText = answerText;
        }

        public int getQuestionNumber() { return questionNumber; }
        public void setQuestionNumber(int questionNumber) { this.questionNumber = questionNumber; }
        public String getAnswerText() { return answerText; }
        public void setAnswerText(String answerText) { this.answerText = answerText; }
    }
}
