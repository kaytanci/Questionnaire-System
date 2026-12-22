package com.otqms.model.exchange;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/** JSON package used to transfer an assessment to a parent. */
public class AssessmentExportPackage {
    private String assessmentId;
    private String childName;
    private String questionnaireTitle;
    private LocalDateTime assignedAt;
    private List<Question> questions = new ArrayList<>();

    public AssessmentExportPackage() {
    }

    public AssessmentExportPackage(String assessmentId, String childName, String questionnaireTitle,
                                  LocalDateTime assignedAt, List<Question> questions) {
        this.assessmentId = assessmentId;
        this.childName = childName;
        this.questionnaireTitle = questionnaireTitle;
        this.assignedAt = assignedAt;
        setQuestions(questions);
    }

    public String getAssessmentId() { return assessmentId; }
    public void setAssessmentId(String assessmentId) { this.assessmentId = assessmentId; }
    public String getChildName() { return childName; }
    public void setChildName(String childName) { this.childName = childName; }
    public String getQuestionnaireTitle() { return questionnaireTitle; }
    public void setQuestionnaireTitle(String questionnaireTitle) { this.questionnaireTitle = questionnaireTitle; }
    public LocalDateTime getAssignedAt() { return assignedAt; }
    public void setAssignedAt(LocalDateTime assignedAt) { this.assignedAt = assignedAt; }
    public List<Question> getQuestions() { return questions; }
    public void setQuestions(List<Question> questions) {
        this.questions = questions == null ? new ArrayList<>() : new ArrayList<>(questions);
    }

    /** A question included in the exported assessment. */
    public static class Question {
        private String sectionName;
        private int questionNumber;
        private String questionText;

        public Question() {
        }

        public Question(String sectionName, int questionNumber, String questionText) {
            this.sectionName = sectionName;
            this.questionNumber = questionNumber;
            this.questionText = questionText;
        }

        public String getSectionName() { return sectionName; }
        public void setSectionName(String sectionName) { this.sectionName = sectionName; }
        public int getQuestionNumber() { return questionNumber; }
        public void setQuestionNumber(int questionNumber) { this.questionNumber = questionNumber; }
        public String getQuestionText() { return questionText; }
        public void setQuestionText(String questionText) { this.questionText = questionText; }
    }
}
