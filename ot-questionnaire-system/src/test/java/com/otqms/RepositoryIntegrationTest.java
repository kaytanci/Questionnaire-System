package com.otqms;

import com.otqms.config.DatabaseManager;
import com.otqms.model.AssessmentStatus;
import com.otqms.model.ChildProfile;
import com.otqms.model.exchange.AssessmentExportPackage;
import com.otqms.model.exchange.ResponseExportPackage;
import com.otqms.repository.AssessmentRepository;
import com.otqms.repository.ChildRepository;
import com.otqms.repository.QuestionnaireRepository;
import com.otqms.service.TherapistService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.List;
import java.util.OptionalLong;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RepositoryIntegrationTest {
    @TempDir
    Path tempDirectory;

    @Test
    void importsAssessmentAndMapsResponseNumbersToQuestions() throws Exception {
        DatabaseManager databaseManager = new DatabaseManager(tempDirectory.resolve("otqms.db"));
        databaseManager.initializeDatabase();

        AssessmentRepository repository = new AssessmentRepository(databaseManager);
        String assessmentId = "assessment-123";
        AssessmentExportPackage exportedAssessment = new AssessmentExportPackage(
                assessmentId,
                "Alex Example",
                "Daily Activities",
                LocalDateTime.of(2026, 1, 15, 10, 0),
                List.of(
                        new AssessmentExportPackage.Question("Home", 1, "Can the child dress independently?"),
                        new AssessmentExportPackage.Question("Home", 2, "Can the child prepare a snack?")));

        repository.upsertImportedAssessment(exportedAssessment);
        OptionalLong questionId = repository.findQuestionIdByAssessmentAndNumber(assessmentId, 2);

        assertTrue(questionId.isPresent());

        ResponseExportPackage response = new ResponseExportPackage(
                assessmentId,
                LocalDateTime.of(2026, 1, 16, 11, 0),
                List.of(new ResponseExportPackage.Answer(2, "With some assistance")));
        repository.importResponse(response, "{\"assessmentId\":\"assessment-123\"}");

        assertEquals(AssessmentStatus.COMPLETED,
                repository.findById(assessmentId).orElseThrow().getStatus());
    }

    @Test
    void deletingChildRemovesItsAssessmentsAndAnswersButPreservesQuestionnaires() throws Exception {
        DatabaseManager databaseManager = new DatabaseManager(tempDirectory.resolve("delete-child.db"));
        databaseManager.initializeDatabase();

        TherapistService therapist = new TherapistService(databaseManager);
        ChildRepository children = new ChildRepository(databaseManager);
        AssessmentRepository assessments = new AssessmentRepository(databaseManager);
        QuestionnaireRepository questionnaires = new QuestionnaireRepository(databaseManager);
        ChildProfile child = therapist.createChildProfile(new ChildProfile(null, "Alex Example", null, null, null));
        ChildProfile otherChild = therapist.createChildProfile(
                new ChildProfile(null, "Jordan Example", null, null, null));
        String assessmentId = "assessment-to-delete";
        assessments.upsertImportedAssessment(new AssessmentExportPackage(
                assessmentId,
                child.getFullName(),
                "Daily Activities",
                LocalDateTime.of(2026, 1, 15, 10, 0),
                List.of(new AssessmentExportPackage.Question("Home", 1, "Can the child dress independently?"))));
        assessments.importResponse(
                new ResponseExportPackage(assessmentId, LocalDateTime.now(),
                        List.of(new ResponseExportPackage.Answer(1, "Yes"))),
                "{\"assessmentId\":\"assessment-to-delete\"}");

        assertTrue(therapist.deleteChild(child.getId()));

        assertTrue(children.findById(child.getId()).isEmpty());
        assertTrue(assessments.findById(assessmentId).isEmpty());
        assertTrue(assessments.findAnswersByAssessmentId(assessmentId).isEmpty());
        assertTrue(children.findById(otherChild.getId()).isPresent());
        assertEquals(List.of("Daily Activities"), questionnaires.findAll().stream()
                .map(questionnaire -> questionnaire.getTitle()).toList());
        assertFalse(therapist.deleteChild(child.getId()));
    }
}
