package com.otqms;

import com.otqms.model.QuestionItem;
import com.otqms.service.NumberingGap;
import com.otqms.service.QuestionGapDetector;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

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

    @Test
    void detectsASingleMiddleGap() {
        List<QuestionItem> questions = IntStream.rangeClosed(1, 12)
                .mapToObj(number -> question(number, "General"))
                .collect(ArrayList::new, ArrayList::add, ArrayList::addAll);
        questions.add(question(14, "General"));

        assertEquals(List.of(new NumberingGap(13, 14, 12, "General")),
                new QuestionGapDetector().detectGaps(questions));
    }

    @Test
    void handlesEmptyAndSingleQuestionSequences() {
        QuestionGapDetector detector = new QuestionGapDetector();

        assertEquals(List.of(), detector.detectGaps(List.of()));
        assertEquals(List.of(), detector.detectGaps(List.of(question(1, "General"))));
        assertEquals(List.of(new NumberingGap(1, 4, null, "General")),
                detector.detectGaps(List.of(question(4, "General"))));
        assertThrows(NullPointerException.class, () -> detector.detectGaps(null));
    }

    private static QuestionItem question(int number, String section) {
        return new QuestionItem(null, null, section, number, "Question " + number, number - 1);
    }
}
