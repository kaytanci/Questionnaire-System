package com.otqms.service;

import com.otqms.model.QuestionItem;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/** Finds missing question numbers in the supplied question order. */
public class QuestionGapDetector {
    public List<NumberingGap> detectGaps(List<QuestionItem> questions) {
        Objects.requireNonNull(questions, "questions");
        List<NumberingGap> gaps = new ArrayList<>();
        if (questions.isEmpty()) {
            return List.of();
        }

        QuestionItem firstQuestion = Objects.requireNonNull(questions.getFirst(), "question");
        if (firstQuestion.getQuestionNumber() > 1) {
            gaps.add(new NumberingGap(1, firstQuestion.getQuestionNumber(), null, firstQuestion.getSectionName()));
        }

        int previousNumber = firstQuestion.getQuestionNumber();
        for (int index = 1; index < questions.size(); index++) {
            QuestionItem currentQuestion = Objects.requireNonNull(questions.get(index), "question");
            int currentNumber = currentQuestion.getQuestionNumber();
            if (currentNumber > previousNumber + 1) {
                gaps.add(new NumberingGap(previousNumber + 1, currentNumber, previousNumber,
                        currentQuestion.getSectionName()));
            }
            previousNumber = currentNumber;
        }
        return List.copyOf(gaps);
    }
}
