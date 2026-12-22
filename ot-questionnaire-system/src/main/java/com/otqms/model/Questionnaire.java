package com.otqms.model;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/** A questionnaire and its ordered question items. */
public class Questionnaire {
    private Long id;
    private String title;
    private String sourceFilename;
    private LocalDateTime createdAt;
    private List<QuestionItem> questions = new ArrayList<>();

    public Questionnaire() {
    }

    public Questionnaire(Long id, String title, String sourceFilename, LocalDateTime createdAt,
                         List<QuestionItem> questions) {
        this.id = id;
        this.title = title;
        this.sourceFilename = sourceFilename;
        this.createdAt = createdAt;
        setQuestions(questions);
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }
    public String getSourceFilename() { return sourceFilename; }
    public void setSourceFilename(String sourceFilename) { this.sourceFilename = sourceFilename; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }
    public List<QuestionItem> getQuestions() { return questions; }
    public void setQuestions(List<QuestionItem> questions) {
        this.questions = questions == null ? new ArrayList<>() : new ArrayList<>(questions);
    }
}
