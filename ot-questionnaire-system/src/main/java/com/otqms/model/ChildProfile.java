package com.otqms.model;

import java.time.LocalDate;
import java.time.LocalDateTime;

/** A child profile stored on the current installation. */
public class ChildProfile {
    private Long id;
    private String fullName;
    private LocalDate birthDate;
    private String notes;
    private LocalDateTime createdAt;

    public ChildProfile() {
    }

    public ChildProfile(Long id, String fullName, LocalDate birthDate, String notes, LocalDateTime createdAt) {
        this.id = id;
        this.fullName = fullName;
        this.birthDate = birthDate;
        this.notes = notes;
        this.createdAt = createdAt;
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getFullName() { return fullName; }
    public void setFullName(String fullName) { this.fullName = fullName; }
    public LocalDate getBirthDate() { return birthDate; }
    public void setBirthDate(LocalDate birthDate) { this.birthDate = birthDate; }
    public String getNotes() { return notes; }
    public void setNotes(String notes) { this.notes = notes; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }
}
