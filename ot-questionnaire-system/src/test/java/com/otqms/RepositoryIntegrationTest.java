package com.otqms;

import com.otqms.config.DatabaseManager;
import com.otqms.model.AssessmentStatus;
import com.otqms.model.exchange.AssessmentExportPackage;
import com.otqms.model.exchange.ResponseExportPackage;
import com.otqms.repository.AssessmentRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.List;
import java.util.OptionalLong;

import static org.junit.jupiter.api.Assertions.assertEquals;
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
}
