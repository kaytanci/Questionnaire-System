package com.otqms.service;

public record AssessmentProgress(int answeredQuestions, int totalQuestions) {
    public int unansweredQuestions() {
        return totalQuestions - answeredQuestions;
    }

    public int percentage() {
        return totalQuestions == 0 ? 0 : answeredQuestions * 100 / totalQuestions;
    }
}
