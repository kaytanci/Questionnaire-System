package com.otqms;

import com.otqms.config.DatabaseManager;
import com.otqms.model.AssessmentStatus;
import com.otqms.model.ChildProfile;
import com.otqms.model.QuestionItem;
import com.otqms.model.Questionnaire;
import com.otqms.model.exchange.ResponseExportPackage;
import com.otqms.service.AssessmentProgress;
import com.otqms.service.NumberingGap;
import com.otqms.service.ParentAssessmentService;
import com.otqms.service.QuestionnaireReview;
import com.otqms.service.TherapistService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class AssessmentWorkflowServiceTest {
    @TempDir
    Path tempDirectory;

    @Test
    void therapistAndParentServicesExchangeAndPersistACompletedAssessment() throws Exception {
        DatabaseManager therapistDatabase = new DatabaseManager(tempDirectory.resolve("therapist/otqms.db"));
        therapistDatabase.initializeDatabase();
        DatabaseManager parentDatabase = new DatabaseManager(tempDirectory.resolve("parent/otqms.db"));
        parentDatabase.initializeDatabase();

        TherapistService therapist = new TherapistService(therapistDatabase);
        ChildProfile child = therapist.createChildProfile(new ChildProfile(
                null, "Alex Example", null, null, null));
        List<QuestionItem> questions = List.of(
                new QuestionItem(null, null, "Daily Living", 1, "Can the child dress?", 0),
                new QuestionItem(null, null, "Daily Living", 2, "Can the child prepare food?", 1));
        QuestionnaireReview review = new QuestionnaireReview(
                Path.of("daily-living.pdf"), questions, List.<NumberingGap>of());
        Questionnaire questionnaire = therapist.saveQuestionnaire("Daily Living", review);
        assertEquals(questionnaire.getId(), therapist.getQuestionnaires().getFirst().getId());
        var assignment = therapist.assignQuestionnaire(child.getId(), questionnaire.getId());

        Path assessmentFile = tempDirectory.resolve("assessment.json");
        therapist.exportAssessment(assignment.getAssessmentId(), assessmentFile);
        assertEquals(AssessmentStatus.AWAITING_RESPONSE,
                therapist.findAssessmentsAwaitingResponse().getFirst().getStatus());

        ParentAssessmentService parent = new ParentAssessmentService(parentDatabase);
        var imported = parent.importAssessment(assessmentFile);
        assertEquals(AssessmentStatus.AWAITING_RESPONSE, imported.getStatus());
        assertEquals(1, parent.getImportedAssessments().size());
        assertEquals("Alex Example", parent.getAssessmentDetails(imported.getAssessmentId()).child().getFullName());
        assertEquals(List.of("Daily Living"), parent.getQuestionsBySection(imported.getAssessmentId())
                .keySet().stream().toList());
        assertEquals(new AssessmentProgress(0, 2), parent.getProgress(imported.getAssessmentId()));
        assertThrows(IllegalStateException.class, () -> parent.exportCompletedResponse(
                imported.getAssessmentId(), tempDirectory.resolve("incomplete.json")));

        parent.saveAnswer(imported.getAssessmentId(), 1, "Yes");
        parent.saveAnswer(imported.getAssessmentId(), 2, "With some help");
        assertEquals(new AssessmentProgress(2, 2), parent.getProgress(imported.getAssessmentId()));

        Path responseFile = tempDirectory.resolve("response.json");
        ResponseExportPackage response = parent.exportCompletedResponse(imported.getAssessmentId(), responseFile);
        assertEquals(assignment.getAssessmentId(), response.getAssessmentId());
        assertEquals(List.of(1, 2), response.getAnswers().stream()
                .map(ResponseExportPackage.Answer::getQuestionNumber).toList());
        assertEquals(AssessmentStatus.COMPLETED, parent.importAssessment(assessmentFile).getStatus());

        var completed = therapist.importResponse(responseFile);
        var details = therapist.getCompletedAssessmentDetails(completed.getAssessmentId());
        assertEquals(AssessmentStatus.COMPLETED, details.assessment().getStatus());
        assertEquals(2, details.answers().size());
        assertEquals(List.of(1, 2), details.answers().stream().map(answer -> answer.getQuestionNumber()).toList());
        assertEquals(1, therapist.getChildAssessmentHistory(child.getId()).size());
        assertEquals(Map.of(1, "Yes", 2, "With some help"), details.answers().stream()
                .collect(java.util.stream.Collectors.toMap(
                        answer -> answer.getQuestionNumber(), answer -> answer.getAnswerText())));
    }
}
