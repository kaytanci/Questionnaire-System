package com.otqms;

import com.otqms.model.exchange.AssessmentExportPackage;
import com.otqms.model.exchange.ResponseExportPackage;
import com.otqms.service.AssessmentExchangeService;
import com.otqms.service.ExchangeValidationException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

class AssessmentExchangeServiceTest {
    @TempDir
    Path tempDirectory;

    @Test
    void exportsAssessmentWithGeneratedIdAndImportsItFromFile() throws Exception {
        AssessmentExchangeService service = new AssessmentExchangeService();
        AssessmentExportPackage assessment = assessment(null);
        Path file = tempDirectory.resolve("assessment.json");

        service.exportAssessment(assessment, file);
        AssessmentExportPackage imported = service.importAssessment(file);

        assertNotNull(assessment.getAssessmentId());
        assertFalse(assessment.getAssessmentId().isBlank());
        assertEquals(assessment.getAssessmentId(), imported.getAssessmentId());
        assertEquals(assessment.getAssignedAt(), imported.getAssignedAt());
        assertEquals(2, imported.getQuestions().size());
    }

    @Test
    void importsResponseAndMatchesAnswersToAssessmentQuestionNumbers() throws Exception {
        AssessmentExchangeService service = new AssessmentExchangeService();
        AssessmentExportPackage assessment = assessment("assessment-123");
        String responseJson = """
                {
                  "assessmentId": "assessment-123",
                  "submittedAt": "2026-12-22T10:30:00",
                  "answers": [
                    {"questionNumber": 2, "answerText": "With help"}
                  ]
                }
                """;

        ResponseExportPackage response = service.importResponse(responseJson, assessment);

        assertEquals("assessment-123", response.getAssessmentId());
        assertEquals(2, response.getAnswers().getFirst().getQuestionNumber());
        assertEquals("With help", response.getAnswers().getFirst().getAnswerText());
    }

    @Test
    void rejectsResponsesWithMismatchedAssessmentIdsOrUnknownQuestions() {
        AssessmentExchangeService service = new AssessmentExchangeService();
        AssessmentExportPackage assessment = assessment("assessment-123");

        String mismatchedId = """
                {"assessmentId":"another-id","submittedAt":"2026-12-22T10:30:00","answers":[]}
                """;
        String unknownQuestion = """
                {"assessmentId":"assessment-123","submittedAt":"2026-12-22T10:30:00",
                 "answers":[{"questionNumber":99,"answerText":"No"}]}
                """;

        assertThrows(ExchangeValidationException.class, () -> service.importResponse(mismatchedId, assessment));
        assertThrows(ExchangeValidationException.class, () -> service.importResponse(unknownQuestion, assessment));
    }

    @Test
    void rejectsResponsesWithMissingRequiredFieldsAndDuplicateNumbers() {
        AssessmentExchangeService service = new AssessmentExchangeService();

        assertThrows(ExchangeValidationException.class,
                () -> service.importResponse("{\"submittedAt\":\"2026-12-22T10:30:00\",\"answers\":[]}"));
        assertThrows(ExchangeValidationException.class, () -> service.importResponse("""
                {"assessmentId":"assessment-123","submittedAt":"2026-12-22T10:30:00",
                 "answers":[{"questionNumber":1}]}
                """));
        assertThrows(ExchangeValidationException.class, () -> service.importResponse("""
                {"assessmentId":"assessment-123","submittedAt":"2026-12-22T10:30:00",
                 "answers":[
                   {"questionNumber":1,"answerText":"Yes"},
                   {"questionNumber":1,"answerText":"No"}
                 ]}
                """));
    }

    private static AssessmentExportPackage assessment(String assessmentId) {
        return new AssessmentExportPackage(
                assessmentId,
                "Alex Example",
                "Daily Activities",
                LocalDateTime.of(2026, 12, 22, 9, 0),
                List.of(
                        new AssessmentExportPackage.Question("Home", 1, "Can the child dress independently?"),
                        new AssessmentExportPackage.Question("Home", 2, "Can the child prepare a snack?")));
    }
}
