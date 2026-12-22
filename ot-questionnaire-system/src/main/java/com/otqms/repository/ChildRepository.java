package com.otqms.repository;

import com.otqms.config.DatabaseManager;
import com.otqms.model.ChildProfile;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/** Persists and searches child profiles. */
public class ChildRepository {
    private final DatabaseManager databaseManager;

    public ChildRepository(DatabaseManager databaseManager) {
        this.databaseManager = Objects.requireNonNull(databaseManager, "databaseManager");
    }

    public long save(ChildProfile child) throws SQLException {
        Objects.requireNonNull(child, "child");
        Objects.requireNonNull(child.getFullName(), "child.fullName");
        if (child.getCreatedAt() == null) {
            child.setCreatedAt(LocalDateTime.now());
        }

        try (Connection connection = databaseManager.getConnection()) {
            if (child.getId() == null) {
                String sql = "INSERT INTO children (full_name, birth_date, notes, created_at) VALUES (?, ?, ?, ?)";
                try (PreparedStatement statement = connection.prepareStatement(sql)) {
                    bindProfile(statement, child, 1);
                    statement.executeUpdate();
                }
                child.setId(lastInsertId(connection));
            } else {
                String update = "UPDATE children SET full_name = ?, birth_date = ?, notes = ?, created_at = ? WHERE id = ?";
                try (PreparedStatement statement = connection.prepareStatement(update)) {
                    bindProfile(statement, child, 1);
                    statement.setLong(5, child.getId());
                    if (statement.executeUpdate() == 0) {
                        String insert = "INSERT INTO children (id, full_name, birth_date, notes, created_at) VALUES (?, ?, ?, ?, ?)";
                        try (PreparedStatement insertStatement = connection.prepareStatement(insert)) {
                            insertStatement.setLong(1, child.getId());
                            bindProfile(insertStatement, child, 2);
                            insertStatement.executeUpdate();
                        }
                    }
                }
            }
            return child.getId();
        }
    }

    public Optional<ChildProfile> findById(long id) throws SQLException {
        String sql = "SELECT id, full_name, birth_date, notes, created_at FROM children WHERE id = ?";
        try (Connection connection = databaseManager.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setLong(1, id);
            try (ResultSet resultSet = statement.executeQuery()) {
                return resultSet.next() ? Optional.of(readProfile(resultSet)) : Optional.empty();
            }
        }
    }

    public boolean deleteById(long id) throws SQLException {
        if (id <= 0) {
            throw new IllegalArgumentException("Child ID must be positive");
        }

        try (Connection connection = databaseManager.getConnection()) {
            connection.setAutoCommit(false);
            try {
                String deleteAssessments = "DELETE FROM assessments WHERE child_id = ?";
                try (PreparedStatement statement = connection.prepareStatement(deleteAssessments)) {
                    statement.setLong(1, id);
                    statement.executeUpdate();
                }

                String deleteChild = "DELETE FROM children WHERE id = ?";
                int deleted;
                try (PreparedStatement statement = connection.prepareStatement(deleteChild)) {
                    statement.setLong(1, id);
                    deleted = statement.executeUpdate();
                }

                connection.commit();
                return deleted > 0;
            } catch (SQLException | RuntimeException exception) {
                connection.rollback();
                throw exception;
            }
        }
    }

    public List<ChildProfile> searchByName(String name) throws SQLException {
        String sql = "SELECT id, full_name, birth_date, notes, created_at FROM children "
                + "WHERE full_name LIKE ? COLLATE NOCASE ORDER BY full_name";
        List<ChildProfile> children = new ArrayList<>();
        try (Connection connection = databaseManager.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, "%" + (name == null ? "" : name) + "%");
            try (ResultSet resultSet = statement.executeQuery()) {
                while (resultSet.next()) {
                    children.add(readProfile(resultSet));
                }
            }
        }
        return children;
    }

    public long upsertByFullName(Connection connection, String fullName) throws SQLException {
        if (fullName == null || fullName.isBlank()) {
            throw new IllegalArgumentException("Child name must not be blank");
        }
        String select = "SELECT id FROM children WHERE full_name = ? COLLATE NOCASE ORDER BY id LIMIT 1";
        try (PreparedStatement statement = connection.prepareStatement(select)) {
            statement.setString(1, fullName);
            try (ResultSet resultSet = statement.executeQuery()) {
                if (resultSet.next()) {
                    return resultSet.getLong("id");
                }
            }
        }

        String insert = "INSERT INTO children (full_name, created_at) VALUES (?, ?)";
        try (PreparedStatement statement = connection.prepareStatement(insert)) {
            statement.setString(1, fullName);
            statement.setString(2, LocalDateTime.now().toString());
            statement.executeUpdate();
        }
        return lastInsertId(connection);
    }

    private static void bindProfile(PreparedStatement statement, ChildProfile child, int start) throws SQLException {
        statement.setString(start, child.getFullName());
        statement.setString(start + 1, child.getBirthDate() == null ? null : child.getBirthDate().toString());
        statement.setString(start + 2, child.getNotes());
        statement.setString(start + 3, child.getCreatedAt().toString());
    }

    private static ChildProfile readProfile(ResultSet resultSet) throws SQLException {
        String birthDate = resultSet.getString("birth_date");
        return new ChildProfile(
                resultSet.getLong("id"),
                resultSet.getString("full_name"),
                birthDate == null ? null : LocalDate.parse(birthDate),
                resultSet.getString("notes"),
                LocalDateTime.parse(resultSet.getString("created_at")));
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
