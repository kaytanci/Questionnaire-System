PRAGMA foreign_keys = ON;

CREATE TABLE IF NOT EXISTS children (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    full_name TEXT NOT NULL,
    birth_date TEXT,
    notes TEXT,
    created_at TEXT NOT NULL
);

CREATE TABLE IF NOT EXISTS questionnaires (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    title TEXT NOT NULL,
    source_filename TEXT,
    created_at TEXT NOT NULL
);

CREATE TABLE IF NOT EXISTS questions (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    questionnaire_id INTEGER NOT NULL,
    section_name TEXT,
    question_number INTEGER NOT NULL,
    question_text TEXT NOT NULL,
    sort_order INTEGER NOT NULL,
    UNIQUE (questionnaire_id, question_number),
    FOREIGN KEY (questionnaire_id) REFERENCES questionnaires(id) ON DELETE CASCADE
);

CREATE TABLE IF NOT EXISTS assessments (
    assessment_id TEXT PRIMARY KEY,
    child_id INTEGER NOT NULL,
    questionnaire_id INTEGER NOT NULL,
    status TEXT NOT NULL,
    assigned_at TEXT NOT NULL,
    completed_at TEXT,
    raw_response_json TEXT,
    FOREIGN KEY (child_id) REFERENCES children(id),
    FOREIGN KEY (questionnaire_id) REFERENCES questionnaires(id)
);

CREATE TABLE IF NOT EXISTS answers (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    assessment_id TEXT NOT NULL,
    question_id INTEGER NOT NULL,
    question_number INTEGER NOT NULL,
    answer_text TEXT,
    answered_at TEXT,
    UNIQUE (assessment_id, question_id),
    FOREIGN KEY (assessment_id) REFERENCES assessments(assessment_id) ON DELETE CASCADE,
    FOREIGN KEY (question_id) REFERENCES questions(id)
);
