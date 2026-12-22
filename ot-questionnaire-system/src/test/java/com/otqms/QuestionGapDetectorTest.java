package com.otqms;

import com.otqms.model.QuestionItem;
import com.otqms.service.NumberingGap;
import com.otqms.service.QuestionGapDetector;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class QuestionGapDetectorTest {
    @Test
    void detectsAnInitialGapAndGapsBetweenQuestions() {
        List<QuestionItem> questions = List.of(
                question(2, "Daily Living"),
                question(5, "Daily Living"),
                question(6, "Daily Living"));

        List<NumberingGap> gaps = new QuestionGapDetector().detectGaps(questions);

        assertEquals(2, gaps.size());
        assertEquals(new NumberingGap(1, 2, null, "Daily Living"), gaps.get(0));
        assertNull(gaps.get(0).afterQuestionNumber());
        assertEquals(new NumberingGap(3, 5, 2, "Daily Living"), gaps.get(1));
    }

    @Test
    void returnsNoGapsForContinuousQuestionNumbers() {
        assertEquals(List.of(), new QuestionGapDetector().detectGaps(List.of(
                question(1, "General"),
                question(2, "General"),
                question(3, "General"))));
    }

    private static QuestionItem question(int number, String section) {
        return new QuestionItem(null, null, section, number, "Question " + number, number - 1);
    }
}
