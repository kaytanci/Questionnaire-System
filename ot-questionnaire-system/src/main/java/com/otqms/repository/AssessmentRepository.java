package com.otqms.repository;

import com.otqms.config.DatabaseManager;
import com.otqms.model.AssessmentAssignment;
import com.otqms.model.AssessmentStatus;
import com.otqms.model.AnswerEntry;
import com.otqms.model.exchange.AssessmentExportPackage;
import com.otqms.model.exchange.ResponseExportPackage;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.Objects;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.OptionalLong;

/** Persists assessment assignments and maps response question numbers to local question IDs. */
public class AssessmentRepository {
    private final DatabaseManager databaseManager;
    private final ChildRepository childRepository;
    private final QuestionnaireRepository questionnaireRepository;

    public AssessmentRepository(DatabaseManager databaseManager) {
        this.databaseManager = Objects.requireNonNull(databaseManager, "databaseManager");
        this.childRepository = new ChildRepository(databaseManager);
        this.questionnaireRepository = new QuestionnaireRepository(databaseManager);
    }

    public void save(AssessmentAssignment assessment) throws SQLException {
        Objects.requireNonNull(assessment, "assessment");
        Objects.requireNonNull(assessment.getAssessmentId(), "assessment.assessmentId");
        Objects.requireNonNull(assessment.getChildId(), "assessment.childId");
        Objects.requireNonNull(assessment.getQuestionnaireId(), "assessment.questionnaireId");
        Objects.requireNonNull(assessment.getStatus(), "assessment.status");
        if (assessment.getAssignedAt() == null) {
            assessment.setAssignedAt(LocalDateTime.now());
        }

        String sql = "INSERT INTO assessments (assessment_id, child_id, questionnaire_id, status, assigned_at, "
                + "completed_at, raw_response_json) VALUES (?, ?, ?, ?, ?, ?, ?) "
                + "ON CONFLICT(assessment_id) DO UPDATE SET child_id = excluded.child_id, "
                + "questionnaire_id = excluded.questionnaire_id, status = excluded.status, "
                + "assigned_at = excluded.assigned_at, completed_at = excluded.completed_at, "
                + "raw_response_json = excluded.raw_response_json";
        try (Connection connection = databaseManager.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            bindAssessment(statement, assessment);
            statement.executeUpdate();
        }
    }

    public Optional<AssessmentAssignment> findById(String assessmentId) throws SQLException {
        String sql = "SELECT assessment_id, child_id, questionnaire_id, status, assigned_at, completed_at, "
                + "raw_response_json FROM assessments WHERE assessment_id = ?";
        try (Connection connection = databaseManager.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, assessmentId);
            try (ResultSet resultSet = statement.executeQuery()) {
                if (!resultSet.next()) {
                    return Optional.empty();
                }
                return Optional.of(readAssessment(resultSet));
            }
        }
    }

    public List<AssessmentAssignment> findAll() throws SQLException {
        String sql = "SELECT assessment_id, child_id, questionnaire_id, status, assigned_at, completed_at, "
                + "raw_response_json FROM assessments ORDER BY assigned_at DESC, assessment_id";
        List<AssessmentAssignment> assessments = new ArrayList<>();
        try (Connection connection = databaseManager.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql);
             ResultSet resultSet = statement.executeQuery()) {
            while (resultSet.next()) {
                assessments.add(readAssessment(resultSet));
            }
        }
        return assessments;
    }

    public List<AssessmentAssignment> findByStatus(AssessmentStatus status) throws SQLException {
        String sql = "SELECT assessment_id, child_id, questionnaire_id, status, assigned_at, completed_at, "
                + "raw_response_json FROM assessments WHERE status = ? ORDER BY assigned_at DESC, assessment_id";
        List<AssessmentAssignment> assessments = new ArrayList<>();
        try (Connection connection = databaseManager.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, status.name());
            try (ResultSet resultSet = statement.executeQuery()) {
                while (resultSet.next()) {
                    assessments.add(readAssessment(resultSet));
                }
            }
        }
        return assessments;
    }

    public List<AssessmentAssignment> findByChildId(long childId) throws SQLException {
        String sql = "SELECT assessment_id, child_id, questionnaire_id, status, assigned_at, completed_at, "
                + "raw_response_json FROM assessments WHERE child_id = ? ORDER BY assigned_at DESC, assessment_id";
        List<AssessmentAssignment> assessments = new ArrayList<>();
        try (Connection connection = databaseManager.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setLong(1, childId);
            try (ResultSet resultSet = statement.executeQuery()) {
                while (resultSet.next()) {
                    assessments.add(readAssessment(resultSet));
                }
            }
        }
        return assessments;
    }

    public List<AnswerEntry> findAnswersByAssessmentId(String assessmentId) throws SQLException {
        String sql = "SELECT id, assessment_id, question_id, question_number, answer_text, answered_at "
                + "FROM answers WHERE assessment_id = ? ORDER BY question_number";
        List<AnswerEntry> answers = new ArrayList<>();
        try (Connection connection = databaseManager.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, assessmentId);
            try (ResultSet resultSet = statement.executeQuery()) {
                while (resultSet.next()) {
                    String answeredAt = resultSet.getString("answered_at");
                    answers.add(new AnswerEntry(
                            resultSet.getLong("id"),
                            resultSet.getString("assessment_id"),
                            resultSet.getLong("question_id"),
                            resultSet.getInt("question_number"),
                            resultSet.getString("answer_text"),
                            answeredAt == null ? null : LocalDateTime.parse(answeredAt)));
                }
            }
        }
        return answers;
    }

    public void upsertImportedAssessment(AssessmentExportPackage imported) throws SQLException {
        Objects.requireNonNull(imported, "imported");
        if (imported.getAssessmentId() == null || imported.getAssessmentId().isBlank()) {
            throw new IllegalArgumentException("Assessment ID must not be blank");
        }
        Objects.requireNonNull(imported.getQuestions(), "imported.questions");
        LocalDateTime assignedAt = imported.getAssignedAt() == null ? LocalDateTime.now() : imported.getAssignedAt();

        try (Connection connection = databaseManager.getConnection()) {
            connection.setAutoCommit(false);
            try {
                long childId = childRepository.upsertByFullName(connection, imported.getChildName());
                long questionnaireId = questionnaireRepository.upsertImported(
                        connection, imported.getQuestionnaireTitle(), imported.getQuestions());
                String sql = "INSERT INTO assessments (assessment_id, child_id, questionnaire_id, status, assigned_at) "
                        + "VALUES (?, ?, ?, ?, ?) ON CONFLICT(assessment_id) DO UPDATE SET "
                        + "child_id = excluded.child_id, questionnaire_id = excluded.questionnaire_id, "
                        + "assigned_at = excluded.assigned_at, status = CASE "
                        + "WHEN assessments.status = 'COMPLETED' THEN assessments.status ELSE excluded.status END";
                try (PreparedStatement statement = connection.prepareStatement(sql)) {
                    statement.setString(1, imported.getAssessmentId());
                    statement.setLong(2, childId);
                    statement.setLong(3, questionnaireId);
                    statement.setString(4, AssessmentStatus.AWAITING_RESPONSE.name());
                    statement.setString(5, assignedAt.toString());
                    statement.executeUpdate();
                }
                connection.commit();
            } catch (SQLException | RuntimeException exception) {
                connection.rollback();
                throw exception;
            }
        }
    }

    public OptionalLong findQuestionIdByAssessmentAndNumber(String assessmentId, int questionNumber)
            throws SQLException {
        String sql = "SELECT q.id FROM assessments a JOIN questions q ON q.questionnaire_id = a.questionnaire_id "
                + "WHERE a.assessment_id = ? AND q.question_number = ?";
        try (Connection connection = databaseManager.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, assessmentId);
            statement.setInt(2, questionNumber);
            try (ResultSet resultSet = statement.executeQuery()) {
                return resultSet.next() ? OptionalLong.of(resultSet.getLong("id")) : OptionalLong.empty();
            }
        }
    }

    public void saveAnswer(String assessmentId, int questionNumber, String answerText, LocalDateTime answeredAt)
            throws SQLException {
        if (assessmentId == null || assessmentId.isBlank()) {
            throw new IllegalArgumentException("Assessment ID must not be blank");
        }
        if (questionNumber < 1) {
            throw new IllegalArgumentException("Question number must be positive");
        }
        LocalDateTime effectiveAnsweredAt = answeredAt == null ? LocalDateTime.now() : answeredAt;
        try (Connection connection = databaseManager.getConnection()) {
            OptionalLong questionId = resolveQuestionId(connection, assessmentId, questionNumber);
            if (questionId.isEmpty()) {
                throw new SQLException("Question number " + questionNumber
                        + " does not belong to assessment " + assessmentId);
            }
            String sql = "INSERT INTO answers (assessment_id, question_id, question_number, answer_text, answered_at) "
                    + "VALUES (?, ?, ?, ?, ?) ON CONFLICT(assessment_id, question_id) DO UPDATE SET "
                    + "question_number = excluded.question_number, answer_text = excluded.answer_text, "
                    + "answered_at = excluded.answered_at";
            try (PreparedStatement statement = connection.prepareStatement(sql)) {
                statement.setString(1, assessmentId);
                statement.setLong(2, questionId.getAsLong());
                statement.setInt(3, questionNumber);
                statement.setString(4, answerText);
                statement.setString(5, effectiveAnsweredAt.toString());
                statement.executeUpdate();
            }
        }
    }

    public void importResponse(ResponseExportPackage response, String rawResponseJson) throws SQLException {
        Objects.requireNonNull(response, "response");
        if (response.getAssessmentId() == null || response.getAssessmentId().isBlank()) {
            throw new IllegalArgumentException("Assessment ID must not be blank");
        }
        LocalDateTime submittedAt = response.getSubmittedAt() == null ? LocalDateTime.now() : response.getSubmittedAt();

        try (Connection connection = databaseManager.getConnection()) {
            connection.setAutoCommit(false);
            try {
                for (ResponseExportPackage.Answer answer : response.getAnswers()) {
                    long questionId = resolveQuestionId(connection, response.getAssessmentId(),
                            answer.getQuestionNumber()).orElseThrow(() ->
                            new SQLException("Question number " + answer.getQuestionNumber()
                                    + " does not belong to assessment " + response.getAssessmentId()));
                    String upsert = "INSERT INTO answers (assessment_id, question_id, question_number, answer_text, "
                            + "answered_at) VALUES (?, ?, ?, ?, ?) ON CONFLICT(assessment_id, question_id) "
                            + "DO UPDATE SET question_number = excluded.question_number, "
                            + "answer_text = excluded.answer_text, answered_at = excluded.answered_at";
                    try (PreparedStatement statement = connection.prepareStatement(upsert)) {
                        statement.setString(1, response.getAssessmentId());
                        statement.setLong(2, questionId);
                        statement.setInt(3, answer.getQuestionNumber());
                        statement.setString(4, answer.getAnswerText());
                        statement.setString(5, submittedAt.toString());
                        statement.executeUpdate();
                    }
                }

                String update = "UPDATE assessments SET status = ?, completed_at = ?, raw_response_json = ? "
                        + "WHERE assessment_id = ?";
                try (PreparedStatement statement = connection.prepareStatement(update)) {
                    statement.setString(1, AssessmentStatus.COMPLETED.name());
                    statement.setString(2, submittedAt.toString());
                    statement.setString(3, rawResponseJson);
                    statement.setString(4, response.getAssessmentId());
                    if (statement.executeUpdate() == 0) {
                        throw new SQLException("Assessment not found: " + response.getAssessmentId());
                    }
                }
                connection.commit();
            } catch (SQLException | RuntimeException exception) {
                connection.rollback();
                throw exception;
            }
        }
    }

    private static OptionalLong resolveQuestionId(Connection connection, String assessmentId, int questionNumber)
            throws SQLException {
        String sql = "SELECT q.id FROM assessments a JOIN questions q ON q.questionnaire_id = a.questionnaire_id "
                + "WHERE a.assessment_id = ? AND q.question_number = ?";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, assessmentId);
            statement.setInt(2, questionNumber);
            try (ResultSet resultSet = statement.executeQuery()) {
                return resultSet.next() ? OptionalLong.of(resultSet.getLong("id")) : OptionalLong.empty();
            }
        }
    }

    private static void bindAssessment(PreparedStatement statement, AssessmentAssignment assessment)
            throws SQLException {
        statement.setString(1, assessment.getAssessmentId());
        statement.setLong(2, assessment.getChildId());
        statement.setLong(3, assessment.getQuestionnaireId());
        statement.setString(4, assessment.getStatus().name());
        statement.setString(5, assessment.getAssignedAt().toString());
        statement.setString(6, assessment.getCompletedAt() == null ? null : assessment.getCompletedAt().toString());
        statement.setString(7, assessment.getRawResponseJson());
    }

    private static AssessmentAssignment readAssessment(ResultSet resultSet) throws SQLException {
        String completedAt = resultSet.getString("completed_at");
        return new AssessmentAssignment(
                resultSet.getString("assessment_id"),
                resultSet.getLong("child_id"),
                resultSet.getLong("questionnaire_id"),
                AssessmentStatus.valueOf(resultSet.getString("status")),
                LocalDateTime.parse(resultSet.getString("assigned_at")),
                completedAt == null ? null : LocalDateTime.parse(completedAt),
                resultSet.getString("raw_response_json"));
    }
}
