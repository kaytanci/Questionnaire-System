package com.otqms.repository;

import com.otqms.config.DatabaseManager;
import com.otqms.model.QuestionItem;
import com.otqms.model.Questionnaire;
import com.otqms.model.exchange.AssessmentExportPackage;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/** Persists questionnaires and their questions. */
public class QuestionnaireRepository {
    private final DatabaseManager databaseManager;

    public QuestionnaireRepository(DatabaseManager databaseManager) {
        this.databaseManager = Objects.requireNonNull(databaseManager, "databaseManager");
    }

    public long save(Questionnaire questionnaire) throws SQLException {
        Objects.requireNonNull(questionnaire, "questionnaire");
        Objects.requireNonNull(questionnaire.getTitle(), "questionnaire.title");
        if (questionnaire.getCreatedAt() == null) {
            questionnaire.setCreatedAt(LocalDateTime.now());
        }

        try (Connection connection = databaseManager.getConnection()) {
            connection.setAutoCommit(false);
            try {
                long questionnaireId = saveQuestionnaireRow(connection, questionnaire);
                for (QuestionItem question : questionnaire.getQuestions()) {
                    upsertQuestion(connection, questionnaireId, question);
                }
                connection.commit();
                questionnaire.setId(questionnaireId);
                return questionnaireId;
            } catch (SQLException | RuntimeException exception) {
                connection.rollback();
                throw exception;
            }
        }
    }

    public Optional<Questionnaire> findById(long id) throws SQLException {
        String sql = "SELECT id, title, source_filename, created_at FROM questionnaires WHERE id = ?";
        try (Connection connection = databaseManager.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setLong(1, id);
            String title;
            String sourceFilename;
            LocalDateTime createdAt;
            try (ResultSet resultSet = statement.executeQuery()) {
                if (!resultSet.next()) {
                    return Optional.empty();
                }
                title = resultSet.getString("title");
                sourceFilename = resultSet.getString("source_filename");
                createdAt = LocalDateTime.parse(resultSet.getString("created_at"));
            }
            return Optional.of(new Questionnaire(id, title, sourceFilename, createdAt, findQuestions(connection, id)));
        }
    }

    public List<Questionnaire> findAll() throws SQLException {
        String sql = "SELECT id, title, source_filename, created_at FROM questionnaires ORDER BY title, id";
        List<Questionnaire> questionnaires = new ArrayList<>();
        try (Connection connection = databaseManager.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            try (ResultSet resultSet = statement.executeQuery()) {
                while (resultSet.next()) {
                    questionnaires.add(new Questionnaire(
                            resultSet.getLong("id"),
                            resultSet.getString("title"),
                            resultSet.getString("source_filename"),
                            LocalDateTime.parse(resultSet.getString("created_at")),
                            List.of()));
                }
            }
            for (Questionnaire questionnaire : questionnaires) {
                questionnaire.setQuestions(findQuestions(connection, questionnaire.getId()));
            }
        }
        return questionnaires;
    }

    public List<QuestionItem> findQuestionsByQuestionnaireId(long questionnaireId) throws SQLException {
        try (Connection connection = databaseManager.getConnection()) {
            return findQuestions(connection, questionnaireId);
        }
    }

    public long upsertImported(Connection connection, String title,
                               List<AssessmentExportPackage.Question> importedQuestions) throws SQLException {
        if (title == null || title.isBlank()) {
            throw new IllegalArgumentException("Questionnaire title must not be blank");
        }

        Long existingId = null;
        String find = "SELECT id FROM questionnaires WHERE title = ? COLLATE NOCASE ORDER BY id LIMIT 1";
        try (PreparedStatement statement = connection.prepareStatement(find)) {
            statement.setString(1, title);
            try (ResultSet resultSet = statement.executeQuery()) {
                if (resultSet.next()) {
                    existingId = resultSet.getLong("id");
                }
            }
        }

        long questionnaireId;
        if (existingId == null) {
            String insert = "INSERT INTO questionnaires (title, created_at) VALUES (?, ?)";
            try (PreparedStatement statement = connection.prepareStatement(insert)) {
                statement.setString(1, title);
                statement.setString(2, LocalDateTime.now().toString());
                statement.executeUpdate();
            }
            questionnaireId = lastInsertId(connection);
        } else {
            questionnaireId = existingId;
        }

        if (importedQuestions != null) {
            int sortOrder = 0;
            for (AssessmentExportPackage.Question question : importedQuestions) {
                QuestionItem item = new QuestionItem(null, questionnaireId, question.getSectionName(),
                        question.getQuestionNumber(), question.getQuestionText(), sortOrder++);
                upsertQuestion(connection, questionnaireId, item);
            }
        }
        return questionnaireId;
    }

    private static long saveQuestionnaireRow(Connection connection, Questionnaire questionnaire) throws SQLException {
        if (questionnaire.getId() == null) {
            String insert = "INSERT INTO questionnaires (title, source_filename, created_at) VALUES (?, ?, ?)";
            try (PreparedStatement statement = connection.prepareStatement(insert)) {
                statement.setString(1, questionnaire.getTitle());
                statement.setString(2, questionnaire.getSourceFilename());
                statement.setString(3, questionnaire.getCreatedAt().toString());
                statement.executeUpdate();
            }
            return lastInsertId(connection);
        }

        String update = "UPDATE questionnaires SET title = ?, source_filename = ?, created_at = ? WHERE id = ?";
        try (PreparedStatement statement = connection.prepareStatement(update)) {
            statement.setString(1, questionnaire.getTitle());
            statement.setString(2, questionnaire.getSourceFilename());
            statement.setString(3, questionnaire.getCreatedAt().toString());
            statement.setLong(4, questionnaire.getId());
            if (statement.executeUpdate() != 0) {
                return questionnaire.getId();
            }
        }

        String insert = "INSERT INTO questionnaires (id, title, source_filename, created_at) VALUES (?, ?, ?, ?)";
        try (PreparedStatement statement = connection.prepareStatement(insert)) {
            statement.setLong(1, questionnaire.getId());
            statement.setString(2, questionnaire.getTitle());
            statement.setString(3, questionnaire.getSourceFilename());
            statement.setString(4, questionnaire.getCreatedAt().toString());
            statement.executeUpdate();
        }
        return questionnaire.getId();
    }

    private static List<QuestionItem> findQuestions(Connection connection, long questionnaireId) throws SQLException {
        String sql = "SELECT id, questionnaire_id, section_name, question_number, question_text, sort_order "
                + "FROM questions WHERE questionnaire_id = ? ORDER BY sort_order, question_number";
        List<QuestionItem> questions = new ArrayList<>();
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setLong(1, questionnaireId);
            try (ResultSet resultSet = statement.executeQuery()) {
                while (resultSet.next()) {
                    questions.add(new QuestionItem(
                            resultSet.getLong("id"),
                            resultSet.getLong("questionnaire_id"),
                            resultSet.getString("section_name"),
                            resultSet.getInt("question_number"),
                            resultSet.getString("question_text"),
                            resultSet.getInt("sort_order")));
                }
            }
        }
        return questions;
    }

    private static void upsertQuestion(Connection connection, long questionnaireId, QuestionItem question)
            throws SQLException {
        String sql = "INSERT INTO questions (questionnaire_id, section_name, question_number, question_text, sort_order) "
                + "VALUES (?, ?, ?, ?, ?) ON CONFLICT(questionnaire_id, question_number) DO UPDATE SET "
                + "section_name = excluded.section_name, question_text = excluded.question_text, "
                + "sort_order = excluded.sort_order";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setLong(1, questionnaireId);
            statement.setString(2, question.getSectionName());
            statement.setInt(3, question.getQuestionNumber());
            statement.setString(4, question.getQuestionText());
            statement.setInt(5, question.getSortOrder());
            statement.executeUpdate();
        }
    }

    private static long lastInsertId(Connection connection) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement("SELECT last_insert_rowid()");
             ResultSet resultSet = statement.executeQuery()) {
            if (!resultSet.next()) {
                throw new SQLException("SQLite did not return the generated row ID");
            }
            return resultSet.getLong(1);
        }
    }
}
