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
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/** Provides parent assessment workflows without depending on Swing. */
public class ParentAssessmentService {
    private final ChildRepository childRepository;
    private final AssessmentRepository assessmentRepository;
    private final QuestionnaireRepository questionnaireRepository;
    private final AssessmentExchangeService assessmentExchangeService;

    public ParentAssessmentService(DatabaseManager databaseManager) {
        this(new ChildRepository(databaseManager), new QuestionnaireRepository(databaseManager),
                new AssessmentRepository(databaseManager), new AssessmentExchangeService());
    }

    public ParentAssessmentService(ChildRepository childRepository, QuestionnaireRepository questionnaireRepository,
                                  AssessmentRepository assessmentRepository,
                                  AssessmentExchangeService assessmentExchangeService) {
        this.childRepository = Objects.requireNonNull(childRepository, "childRepository");
        this.assessmentRepository = Objects.requireNonNull(assessmentRepository, "assessmentRepository");
        this.questionnaireRepository = Objects.requireNonNull(questionnaireRepository, "questionnaireRepository");
        this.assessmentExchangeService = Objects.requireNonNull(assessmentExchangeService, "assessmentExchangeService");
    }

    public AssessmentAssignment importAssessment(Path assessmentPath) throws IOException, SQLException {
        AssessmentExportPackage imported = assessmentExchangeService.importAssessment(assessmentPath);
        assessmentRepository.upsertImportedAssessment(imported);
        return findAssessment(imported.getAssessmentId());
    }

    public List<AssessmentAssignment> getImportedAssessments() throws SQLException {
        return assessmentRepository.findAll();
    }

    public AssessmentDetails getAssessmentDetails(String assessmentId) throws SQLException {
        AssessmentAssignment assessment = findAssessment(assessmentId);
        ChildProfile child = childRepository.findById(assessment.getChildId())
                .orElseThrow(() -> new SQLException("Child not found: " + assessment.getChildId()));
        Questionnaire questionnaire = questionnaireRepository.findById(assessment.getQuestionnaireId())
                .orElseThrow(() -> new SQLException("Questionnaire not found: " + assessment.getQuestionnaireId()));
        List<AnswerEntry> answers = assessmentRepository.findAnswersByAssessmentId(assessmentId);
        return new AssessmentDetails(assessment, child, questionnaire, answers);
    }

    public Map<String, List<QuestionItem>> getQuestionsBySection(String assessmentId) throws SQLException {
        Questionnaire questionnaire = getQuestionnaire(assessmentId);
        Map<String, List<QuestionItem>> grouped = new LinkedHashMap<>();
        for (QuestionItem question : questionnaire.getQuestions()) {
            String sectionName = question.getSectionName() == null || question.getSectionName().isBlank()
                    ? "General" : question.getSectionName();
            grouped.computeIfAbsent(sectionName, ignored -> new ArrayList<>()).add(question);
        }
        grouped.replaceAll((section, questions) -> List.copyOf(questions));
        return Collections.unmodifiableMap(grouped);
    }

    public AssessmentProgress getProgress(String assessmentId) throws SQLException {
        Questionnaire questionnaire = getQuestionnaire(assessmentId);
        Set<Integer> questionNumbers = questionnaire.getQuestions().stream()
                .map(QuestionItem::getQuestionNumber)
                .collect(Collectors.toSet());
        long answeredCount = assessmentRepository.findAnswersByAssessmentId(assessmentId).stream()
                .filter(answer -> answer.getAnswerText() != null && !answer.getAnswerText().isBlank())
                .map(AnswerEntry::getQuestionNumber)
                .filter(questionNumbers::contains)
                .distinct()
                .count();
        return new AssessmentProgress((int) answeredCount, questionnaire.getQuestions().size());
    }

    public void saveAnswer(String assessmentId, int questionNumber, String answerText) throws SQLException {
        AssessmentAssignment assessment = findAssessment(assessmentId);
        if (assessment.getStatus() == AssessmentStatus.COMPLETED) {
            throw new IllegalStateException("Completed assessments cannot be edited: " + assessmentId);
        }
        assessmentRepository.saveAnswer(assessmentId, questionNumber, answerText, LocalDateTime.now());
    }

    public ResponseExportPackage exportCompletedResponse(String assessmentId, Path destination)
            throws IOException, SQLException {
        AssessmentAssignment assessment = findAssessment(assessmentId);
        if (assessment.getStatus() == AssessmentStatus.COMPLETED) {
            throw new IllegalStateException("Assessment is already completed: " + assessmentId);
        }
        Questionnaire questionnaire = getQuestionnaire(assessmentId);
        AssessmentProgress progress = getProgress(assessmentId);
        if (progress.answeredQuestions() != progress.totalQuestions()) {
            throw new IllegalStateException("All questions must be answered before exporting the response");
        }

        Map<Integer, String> answersByQuestion = assessmentRepository.findAnswersByAssessmentId(assessmentId).stream()
                .collect(Collectors.toMap(AnswerEntry::getQuestionNumber, AnswerEntry::getAnswerText));
        LocalDateTime submittedAt = LocalDateTime.now();
        List<ResponseExportPackage.Answer> answers = questionnaire.getQuestions().stream()
                .map(question -> new ResponseExportPackage.Answer(
                        question.getQuestionNumber(), answersByQuestion.get(question.getQuestionNumber())))
                .toList();
        ResponseExportPackage response = new ResponseExportPackage(assessmentId, submittedAt, answers);
        String json = assessmentExchangeService.exportResponse(response);
        Files.writeString(destination, json, StandardCharsets.UTF_8);

        assessment.setStatus(AssessmentStatus.COMPLETED);
        assessment.setCompletedAt(submittedAt);
        assessment.setRawResponseJson(json);
        assessmentRepository.save(assessment);
        return response;
    }

    private Questionnaire getQuestionnaire(String assessmentId) throws SQLException {
        AssessmentAssignment assessment = findAssessment(assessmentId);
        return questionnaireRepository.findById(assessment.getQuestionnaireId())
                .orElseThrow(() -> new SQLException("Questionnaire not found: " + assessment.getQuestionnaireId()));
    }

    private AssessmentAssignment findAssessment(String assessmentId) throws SQLException {
        return assessmentRepository.findById(assessmentId)
                .orElseThrow(() -> new IllegalArgumentException("Assessment not found: " + assessmentId));
    }
}
