package com.otqms.model;

/** A numbered question belonging to a questionnaire. */
public class QuestionItem {
    private Long id;
    private Long questionnaireId;
    private String sectionName;
    private int questionNumber;
    private String questionText;
    private int sortOrder;

    public QuestionItem() {
    }

    public QuestionItem(Long id, Long questionnaireId, String sectionName, int questionNumber,
                        String questionText, int sortOrder) {
        this.id = id;
        this.questionnaireId = questionnaireId;
        this.sectionName = sectionName;
        this.questionNumber = questionNumber;
        this.questionText = questionText;
        this.sortOrder = sortOrder;
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public Long getQuestionnaireId() { return questionnaireId; }
    public void setQuestionnaireId(Long questionnaireId) { this.questionnaireId = questionnaireId; }
    public String getSectionName() { return sectionName; }
    public void setSectionName(String sectionName) { this.sectionName = sectionName; }
    public int getQuestionNumber() { return questionNumber; }
    public void setQuestionNumber(int questionNumber) { this.questionNumber = questionNumber; }
    public String getQuestionText() { return questionText; }
    public void setQuestionText(String questionText) { this.questionText = questionText; }
    public int getSortOrder() { return sortOrder; }
    public void setSortOrder(int sortOrder) { this.sortOrder = sortOrder; }
}
