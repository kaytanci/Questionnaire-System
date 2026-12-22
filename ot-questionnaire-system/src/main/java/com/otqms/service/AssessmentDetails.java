package com.otqms.service;

import com.otqms.model.AnswerEntry;
import com.otqms.model.AssessmentAssignment;
import com.otqms.model.ChildProfile;
import com.otqms.model.Questionnaire;

import java.util.List;

/** Assessment metadata, child, questionnaire, and saved answers. */
public record AssessmentDetails(AssessmentAssignment assessment, ChildProfile child, Questionnaire questionnaire,
                                List<AnswerEntry> answers) {
    public AssessmentDetails {
        answers = List.copyOf(answers);
    }
}
