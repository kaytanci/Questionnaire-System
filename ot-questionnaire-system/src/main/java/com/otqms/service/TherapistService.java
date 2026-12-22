package com.otqms.service;

import com.otqms.config.DatabaseManager;
import com.otqms.model.AnswerEntry;
import com.otqms.model.AssessmentAssignment;
import com.otqms.model.AssessmentStatus;
import com.otqms.model.ChildProfile;
import com.otqms.model.QuestionItem;
import com.otqms.model.Questionnaire;
import com.otqms.model.exchange.AssessmentExportPackage;
import com.otqms.model.exchange.ResponseExportPackage;
import com.otqms.repository.AssessmentRepository;
import com.otqms.repository.ChildRepository;
import com.otqms.repository.QuestionnaireRepository;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

/** Provides therapist workflows without depending on Swing. */
public class TherapistService {
    private final ChildRepository childRepository;
    private final QuestionnaireRepository questionnaireRepository;
    private final AssessmentRepository assessmentRepository;
    private final PdfQuestionnaireParser pdfQuestionnaireParser;
    private final QuestionGapDetector questionGapDetector;
    private final AssessmentExchangeService assessmentExchangeService;

    public TherapistService(DatabaseManager databaseManager) {
        this(new ChildRepository(databaseManager), new QuestionnaireRepository(databaseManager),
                new AssessmentRepository(databaseManager), new PdfQuestionnaireParser(), new QuestionGapDetector(),
                new AssessmentExchangeService());
    }

    public TherapistService(ChildRepository childRepository, QuestionnaireRepository questionnaireRepository,
                           AssessmentRepository assessmentRepository, PdfQuestionnaireParser pdfQuestionnaireParser,
                           QuestionGapDetector questionGapDetector,
                           AssessmentExchangeService assessmentExchangeService) {
        this.childRepository = Objects.requireNonNull(childRepository, "childRepository");
        this.questionnaireRepository = Objects.requireNonNull(questionnaireRepository, "questionnaireRepository");
        this.assessmentRepository = Objects.requireNonNull(assessmentRepository, "assessmentRepository");
        this.pdfQuestionnaireParser = Objects.requireNonNull(pdfQuestionnaireParser, "pdfQuestionnaireParser");
        this.questionGapDetector = Objects.requireNonNull(questionGapDetector, "questionGapDetector");
        this.assessmentExchangeService = Objects.requireNonNull(assessmentExchangeService, "assessmentExchangeService");
    }

    public ChildProfile createChildProfile(ChildProfile child) throws SQLException {
        childRepository.save(child);
        return child;
    }

    public List<ChildProfile> searchChildren(String name) throws SQLException {
        return childRepository.searchByName(name);
    }

    public boolean deleteChild(long childId) throws SQLException {
        if (childId <= 0) {
            throw new IllegalArgumentException("Child ID must be positive");
        }
        return childRepository.deleteById(childId);
    }

    public List<Questionnaire> getQuestionnaires() throws SQLException {
        return questionnaireRepository.findAll();
    }

    public QuestionnaireReview reviewQuestionnairePdf(Path pdfPath) throws IOException {
        List<QuestionItem> questions = pdfQuestionnaireParser.parse(pdfPath);
        return new QuestionnaireReview(pdfPath, questions, questionGapDetector.detectGaps(questions));
    }

    public Questionnaire saveQuestionnaire(String title, QuestionnaireReview review) throws SQLException {
        Objects.requireNonNull(review, "review");
        Questionnaire questionnaire = new Questionnaire(null, title, review.sourcePath().getFileName().toString(),
                LocalDateTime.now(), review.questions());
        long id = questionnaireRepository.save(questionnaire);
        return questionnaireRepository.findById(id)
                .orElseThrow(() -> new SQLException("Saved questionnaire could not be found: " + id));
    }

    public AssessmentAssignment assignQuestionnaire(long childId, long questionnaireId) throws SQLException {
        ChildProfile child = childRepository.findById(childId)
                .orElseThrow(() -> new IllegalArgumentException("Child not found: " + childId));
        Questionnaire questionnaire = questionnaireRepository.findById(questionnaireId)
                .orElseThrow(() -> new IllegalArgumentException("Questionnaire not found: " + questionnaireId));
        if (questionnaire.getQuestions().isEmpty()) {
            throw new IllegalArgumentException("Cannot assign a questionnaire with no questions");
        }

        AssessmentAssignment assessment = new AssessmentAssignment(
                UUID.randomUUID().toString(),
                child.getId(),
                questionnaire.getId(),
                AssessmentStatus.PENDING,
                LocalDateTime.now(),
                null,
                null);
        assessmentRepository.save(assessment);
        return assessment;
    }

    public AssessmentExportPackage exportAssessment(String assessmentId, Path destination)
            throws SQLException, IOException {
        AssessmentAssignment assessment = findAssessment(assessmentId);
        if (assessment.getStatus() == AssessmentStatus.COMPLETED) {
            throw new IllegalStateException("Completed assessments cannot be exported again");
        }

        AssessmentExportPackage exportPackage = toExportPackage(assessment);
        assessmentExchangeService.exportAssessment(exportPackage, destination);
        assessment.setStatus(AssessmentStatus.AWAITING_RESPONSE);
        assessmentRepository.save(assessment);
        return exportPackage;
    }

    public AssessmentAssignment importResponse(Path responsePath) throws IOException, SQLException {
        String rawJson = Files.readString(responsePath, StandardCharsets.UTF_8);
        ResponseExportPackage response = assessmentExchangeService.importResponse(rawJson);
        AssessmentAssignment assessment = findAssessment(response.getAssessmentId());
        AssessmentExportPackage expectedAssessment = toExportPackage(assessment);
        response = assessmentExchangeService.importResponse(rawJson, expectedAssessment);
        assessmentRepository.importResponse(response, rawJson);
        return findAssessment(response.getAssessmentId());
    }

    public List<AssessmentAssignment> findAssessmentsAwaitingResponse() throws SQLException {
        return assessmentRepository.findByStatus(AssessmentStatus.AWAITING_RESPONSE);
    }

    public AssessmentDetails getCompletedAssessmentDetails(String assessmentId) throws SQLException {
        AssessmentAssignment assessment = findAssessment(assessmentId);
        if (assessment.getStatus() != AssessmentStatus.COMPLETED) {
            throw new IllegalStateException("Assessment is not completed: " + assessmentId);
        }
        return loadDetails(assessment);
    }

    public List<AssessmentAssignment> getChildAssessmentHistory(long childId) throws SQLException {
        if (childRepository.findById(childId).isEmpty()) {
            throw new IllegalArgumentException("Child not found: " + childId);
        }
        return assessmentRepository.findByChildId(childId);
    }

    private AssessmentAssignment findAssessment(String assessmentId) throws SQLException {
        return assessmentRepository.findById(assessmentId)
                .orElseThrow(() -> new IllegalArgumentException("Assessment not found: " + assessmentId));
    }

    private AssessmentExportPackage toExportPackage(AssessmentAssignment assessment) throws SQLException {
        ChildProfile child = childRepository.findById(assessment.getChildId())
                .orElseThrow(() -> new SQLException("Child not found: " + assessment.getChildId()));
        Questionnaire questionnaire = questionnaireRepository.findById(assessment.getQuestionnaireId())
                .orElseThrow(() -> new SQLException("Questionnaire not found: " + assessment.getQuestionnaireId()));
        List<AssessmentExportPackage.Question> questions = questionnaire.getQuestions().stream()
                .map(question -> new AssessmentExportPackage.Question(
                        question.getSectionName(), question.getQuestionNumber(), question.getQuestionText()))
                .toList();
        return new AssessmentExportPackage(
                assessment.getAssessmentId(),
                child.getFullName(),
                questionnaire.getTitle(),
                assessment.getAssignedAt(),
                questions);
    }

    private AssessmentDetails loadDetails(AssessmentAssignment assessment) throws SQLException {
        ChildProfile child = childRepository.findById(assessment.getChildId())
                .orElseThrow(() -> new SQLException("Child not found: " + assessment.getChildId()));
        Questionnaire questionnaire = questionnaireRepository.findById(assessment.getQuestionnaireId())
                .orElseThrow(() -> new SQLException("Questionnaire not found: " + assessment.getQuestionnaireId()));
        List<AnswerEntry> answers = assessmentRepository.findAnswersByAssessmentId(assessment.getAssessmentId());
        return new AssessmentDetails(assessment, child, questionnaire, answers);
    }
}
