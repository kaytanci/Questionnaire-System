package com.otqms.service;

import com.otqms.model.QuestionItem;

import java.nio.file.Path;
import java.util.List;
import java.util.Objects;

/** Parsed questionnaire data and numbering gaps awaiting therapist review. */
public record QuestionnaireReview(Path sourcePath, List<QuestionItem> questions, List<NumberingGap> gaps) {
    public QuestionnaireReview {
        Objects.requireNonNull(sourcePath, "sourcePath");
        questions = List.copyOf(questions);
        gaps = List.copyOf(gaps);
    }
}
