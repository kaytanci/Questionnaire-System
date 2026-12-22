package com.otqms.model;

import java.time.LocalDateTime;

/** An assessment assigned to a child. */
public class AssessmentAssignment {
    private String assessmentId;
    private Long childId;
    private Long questionnaireId;
    private AssessmentStatus status;
    private LocalDateTime assignedAt;
    private LocalDateTime completedAt;
    private String rawResponseJson;

    public AssessmentAssignment() {
    }

    public AssessmentAssignment(String assessmentId, Long childId, Long questionnaireId, AssessmentStatus status,
                                LocalDateTime assignedAt, LocalDateTime completedAt, String rawResponseJson) {
        this.assessmentId = assessmentId;
        this.childId = childId;
        this.questionnaireId = questionnaireId;
        this.status = status;
        this.assignedAt = assignedAt;
        this.completedAt = completedAt;
        this.rawResponseJson = rawResponseJson;
    }

    public String getAssessmentId() { return assessmentId; }
    public void setAssessmentId(String assessmentId) { this.assessmentId = assessmentId; }
    public Long getChildId() { return childId; }
    public void setChildId(Long childId) { this.childId = childId; }
    public Long getQuestionnaireId() { return questionnaireId; }
    public void setQuestionnaireId(Long questionnaireId) { this.questionnaireId = questionnaireId; }
    public AssessmentStatus getStatus() { return status; }
    public void setStatus(AssessmentStatus status) { this.status = status; }
    public LocalDateTime getAssignedAt() { return assignedAt; }
    public void setAssignedAt(LocalDateTime assignedAt) { this.assignedAt = assignedAt; }
    public LocalDateTime getCompletedAt() { return completedAt; }
    public void setCompletedAt(LocalDateTime completedAt) { this.completedAt = completedAt; }
    public String getRawResponseJson() { return rawResponseJson; }
    public void setRawResponseJson(String rawResponseJson) { this.rawResponseJson = rawResponseJson; }
}
