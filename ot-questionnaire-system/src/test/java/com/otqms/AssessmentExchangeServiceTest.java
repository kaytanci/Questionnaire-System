package com.otqms;

import com.otqms.model.exchange.AssessmentExportPackage;
import com.otqms.model.exchange.ResponseExportPackage;
import com.otqms.service.AssessmentExchangeService;
import com.otqms.service.ExchangeValidationException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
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
    void roundTripsAssessmentAndResponsePackagesAsJsonStrings() throws Exception {
        AssessmentExchangeService service = new AssessmentExchangeService();
        AssessmentExportPackage expectedAssessment = assessment("assessment-round-trip");

        String assessmentJson = service.exportAssessment(expectedAssessment);
        AssessmentExportPackage importedAssessment = service.importAssessment(assessmentJson);
        ResponseExportPackage expectedResponse = new ResponseExportPackage(
                expectedAssessment.getAssessmentId(),
                LocalDateTime.of(2026, 12, 22, 10, 30),
                List.of(
                        new ResponseExportPackage.Answer(1, "Yes"),
                        new ResponseExportPackage.Answer(2, "With help")));

        String responseJson = service.exportResponse(expectedResponse);
        ResponseExportPackage importedResponse = service.importResponse(
                responseJson, importedAssessment);

        assertEquals(expectedAssessment.getAssessmentId(), importedAssessment.getAssessmentId());
        assertEquals(expectedAssessment.getQuestions().get(1).getQuestionNumber(),
                importedAssessment.getQuestions().get(1).getQuestionNumber());
        assertEquals(expectedResponse.getSubmittedAt(), importedResponse.getSubmittedAt());
        assertEquals(List.of(1, 2), importedResponse.getAnswers().stream()
                .map(ResponseExportPackage.Answer::getQuestionNumber).toList());
        assertEquals(List.of("Yes", "With help"), importedResponse.getAnswers().stream()
                .map(ResponseExportPackage.Answer::getAnswerText).toList());
    }

    @Test
    void generatesAnAssessmentIdWhenTheExistingIdIsBlank() throws Exception {
        AssessmentExchangeService service = new AssessmentExchangeService();
        AssessmentExportPackage assessment = assessment(" ");

        AssessmentExportPackage imported = service.importAssessment(service.exportAssessment(assessment));

        assertNotNull(assessment.getAssessmentId());
        assertFalse(assessment.getAssessmentId().isBlank());
        assertEquals(assessment.getAssessmentId(), imported.getAssessmentId());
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

    @Test
    void rejectsMissingAssessmentFieldsAndMalformedJson() {
        AssessmentExchangeService service = new AssessmentExchangeService();

        assertThrows(ExchangeValidationException.class, () -> service.importAssessment("""
                {"assessmentId":"assessment-123","questionnaireTitle":"Daily Activities",
                 "assignedAt":"2026-12-22T09:00:00",
                 "questions":[{"questionNumber":1,"questionText":"Question?"}]}
                """));
        assertThrows(IOException.class, () -> service.importAssessment("{malformed"));
        assertThrows(IOException.class, () -> service.importResponse("{malformed"));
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
