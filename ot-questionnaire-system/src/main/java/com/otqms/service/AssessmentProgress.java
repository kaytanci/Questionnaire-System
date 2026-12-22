package com.otqms.service;

/** Answered and total question counts for an assessment. */
public record AssessmentProgress(int answeredQuestions, int totalQuestions) {
    public int unansweredQuestions() {
        return totalQuestions - answeredQuestions;
    }

    public int percentage() {
        return totalQuestions == 0 ? 0 : answeredQuestions * 100 / totalQuestions;
    }
}
