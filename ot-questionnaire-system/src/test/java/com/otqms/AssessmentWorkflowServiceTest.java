package com.otqms;

import com.otqms.config.DatabaseManager;
import com.otqms.model.AnswerEntry;
import com.otqms.model.AssessmentStatus;
import com.otqms.model.ChildProfile;
import com.otqms.model.QuestionItem;
import com.otqms.model.Questionnaire;
import com.otqms.model.exchange.ResponseExportPackage;
import com.otqms.repository.AssessmentRepository;
import com.otqms.repository.ChildRepository;
import com.otqms.repository.QuestionnaireRepository;
import com.otqms.service.AssessmentProgress;
import com.otqms.service.NumberingGap;
import com.otqms.service.ParentAssessmentService;
import com.otqms.service.QuestionnaireReview;
import com.otqms.service.TherapistService;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.List;
import java.util.Map;
import java.util.OptionalLong;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AssessmentWorkflowServiceTest {
    @TempDir
    Path tempDirectory;

    @Test
    void therapistAndParentCompleteAHeadlessCrossDatabaseAssessmentWorkflow() throws Exception {
        DatabaseManager therapistDatabase = new DatabaseManager(tempDirectory.resolve("therapist/otqms.db"));
        therapistDatabase.initializeDatabase();
        DatabaseManager parentDatabase = new DatabaseManager(tempDirectory.resolve("parent/otqms.db"));
        parentDatabase.initializeDatabase();
        assertForeignKeysEnabled(therapistDatabase);
        assertForeignKeysEnabled(parentDatabase);

        TherapistService therapist = new TherapistService(therapistDatabase);
        ChildProfile child = therapist.createChildProfile(new ChildProfile(
                null, "Alex Example", null, null, null));
        assertEquals(List.of("Alex Example"), therapist.searchChildren("Alex").stream()
                .map(ChildProfile::getFullName).toList());

        Path pdfPath = tempDirectory.resolve("daily-living.pdf");
        createQuestionnairePdf(pdfPath);
        QuestionnaireReview review = therapist.reviewQuestionnairePdf(pdfPath);
        assertEquals(List.of(1, 3, 4), review.questions().stream().map(QuestionItem::getQuestionNumber).toList());
        assertEquals(List.of(new NumberingGap(2, 3, 1, "SELF-CARE SKILLS")), review.gaps());
        assertEquals("Can the child dress without help?", review.questions().getFirst().getQuestionText());

        Questionnaire questionnaire = therapist.saveQuestionnaire("Daily Living", review);
        assertEquals(questionnaire.getId(), therapist.getQuestionnaires().getFirst().getId());
        assertEquals(List.of(1, 3, 4), questionnaire.getQuestions().stream()
                .map(QuestionItem::getQuestionNumber).toList());
        var assignment = therapist.assignQuestionnaire(child.getId(), questionnaire.getId());
        assertEquals(AssessmentStatus.PENDING, assignment.getStatus());

        Path assessmentFile = tempDirectory.resolve("assessment.json");
        therapist.exportAssessment(assignment.getAssessmentId(), assessmentFile);
        assertEquals(AssessmentStatus.AWAITING_RESPONSE,
                therapist.findAssessmentsAwaitingResponse().getFirst().getStatus());

        ParentAssessmentService parent = new ParentAssessmentService(parentDatabase);
        ChildRepository parentChildren = new ChildRepository(parentDatabase);
        QuestionnaireRepository parentQuestionnaires = new QuestionnaireRepository(parentDatabase);
        AssessmentRepository parentAssessments = new AssessmentRepository(parentDatabase);
        assertTrue(parent.getImportedAssessments().isEmpty());
        assertTrue(parentChildren.searchByName("").isEmpty());
        assertTrue(parentQuestionnaires.findAll().isEmpty());

        var imported = parent.importAssessment(assessmentFile);
        assertEquals(AssessmentStatus.AWAITING_RESPONSE, imported.getStatus());
        assertEquals(1, parent.getImportedAssessments().size());
        assertEquals(1, parentChildren.searchByName("").size());
        assertEquals(1, parentQuestionnaires.findAll().size());

        var importedDetails = parent.getAssessmentDetails(imported.getAssessmentId());
        assertEquals("Alex Example", importedDetails.child().getFullName());
        assertEquals("Daily Living", importedDetails.questionnaire().getTitle());
        assertEquals(List.of(1, 3, 4), importedDetails.questionnaire().getQuestions().stream()
                .map(QuestionItem::getQuestionNumber).toList());
        Map<String, List<QuestionItem>> sections = parent.getQuestionsBySection(imported.getAssessmentId());
        assertEquals(List.of("SELF-CARE SKILLS", "PLAY AND SOCIAL SKILLS"),
                sections.keySet().stream().toList());
        assertEquals(List.of(1, 3), sections.get("SELF-CARE SKILLS").stream()
                .map(QuestionItem::getQuestionNumber).toList());
        assertEquals(new AssessmentProgress(0, 3), parent.getProgress(imported.getAssessmentId()));
        assertThrows(IllegalStateException.class, () -> parent.exportCompletedResponse(
                imported.getAssessmentId(), tempDirectory.resolve("incomplete.json")));

        parent.saveAnswer(imported.getAssessmentId(), 1, "Yes");
        parent.saveAnswer(imported.getAssessmentId(), 3, "With some help");
        assertEquals(new AssessmentProgress(2, 3), parent.getProgress(imported.getAssessmentId()));
        parent.saveAnswer(imported.getAssessmentId(), 4, "No answer");
        assertEquals(new AssessmentProgress(3, 3), parent.getProgress(imported.getAssessmentId()));
        assertQuestionMapping(parentAssessments, imported.getAssessmentId(),
                parent.getAssessmentDetails(imported.getAssessmentId()).answers());

        Path mismatchedResponseFile = tempDirectory.resolve("mismatched-response.json");
        Files.writeString(mismatchedResponseFile, """
                {
                  "assessmentId": "not-the-assigned-assessment",
                  "submittedAt": "2026-12-22T10:30:00",
                  "answers": [{"questionNumber": 1, "answerText": "Corrupt"}]
                }
                """);
        assertThrows(IllegalArgumentException.class, () -> therapist.importResponse(mismatchedResponseFile));
        AssessmentRepository therapistAssessments = new AssessmentRepository(therapistDatabase);
        assertEquals(AssessmentStatus.AWAITING_RESPONSE,
                therapistAssessments.findById(assignment.getAssessmentId()).orElseThrow().getStatus());
        assertTrue(therapistAssessments.findAnswersByAssessmentId(assignment.getAssessmentId()).isEmpty());

        Path responseFile = tempDirectory.resolve("response.json");
        ResponseExportPackage response = parent.exportCompletedResponse(imported.getAssessmentId(), responseFile);
        assertEquals(assignment.getAssessmentId(), response.getAssessmentId());
        assertEquals(List.of(1, 3, 4), response.getAnswers().stream()
                .map(ResponseExportPackage.Answer::getQuestionNumber).toList());
        assertEquals(AssessmentStatus.COMPLETED, parent.getAssessmentDetails(imported.getAssessmentId())
                .assessment().getStatus());

        var completed = therapist.importResponse(responseFile);
        var details = therapist.getCompletedAssessmentDetails(completed.getAssessmentId());
        assertEquals(AssessmentStatus.COMPLETED, details.assessment().getStatus());
        assertEquals(3, details.answers().size());
        assertEquals(List.of(1, 3, 4), details.answers().stream()
                .map(AnswerEntry::getQuestionNumber).toList());
        assertQuestionMapping(therapistAssessments, assignment.getAssessmentId(), details.answers());
        assertEquals(1, therapist.getChildAssessmentHistory(child.getId()).size());
        assertEquals(Map.of(1, "Yes", 3, "With some help", 4, "No answer"), details.answers().stream()
                .collect(Collectors.toMap(AnswerEntry::getQuestionNumber, AnswerEntry::getAnswerText)));
    }

    private static void createQuestionnairePdf(Path pdfPath) throws Exception {
        try (PDDocument document = new PDDocument()) {
            PDPage page = new PDPage();
            document.addPage(page);
            try (PDPageContentStream content = new PDPageContentStream(document, page)) {
                content.beginText();
                content.setFont(new PDType1Font(Standard14Fonts.FontName.HELVETICA), 12);
                content.newLineAtOffset(50, 750);
                for (String line : List.of(
                        "SELF-CARE SKILLS",
                        "1. Can the child dress without help?",
                        "3. Can the child prepare a snack?",
                        "PLAY AND SOCIAL SKILLS",
                        "4. Does the child join in group play?")) {
                    content.showText(line);
                    content.newLineAtOffset(0, -18);
                }
                content.endText();
            }
            document.save(pdfPath.toFile());
        }
    }

    private static void assertForeignKeysEnabled(DatabaseManager databaseManager) throws Exception {
        try (Connection connection = databaseManager.getConnection();
             Statement statement = connection.createStatement();
             ResultSet resultSet = statement.executeQuery("PRAGMA foreign_keys")) {
            assertTrue(resultSet.next());
            assertEquals(1, resultSet.getInt(1));
        }
    }

    private static void assertQuestionMapping(AssessmentRepository repository, String assessmentId,
                                              List<AnswerEntry> answers) throws Exception {
        for (AnswerEntry answer : answers) {
            OptionalLong questionId = repository.findQuestionIdByAssessmentAndNumber(
                    assessmentId, answer.getQuestionNumber());
            assertTrue(questionId.isPresent());
            assertEquals(questionId.getAsLong(), answer.getQuestionId());
        }
    }
}
