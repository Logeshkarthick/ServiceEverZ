package com.rvz.serviceeverz.dto.response;

import java.time.LocalDateTime;

public class ProblemNoteResponse {

    private Long id;
    private Long problemId;
    private String problemNumber;
    private String noteText;
    private Long createdBySpId;
    private String createdBySpName;
    private Long updatedBySpId;
    private String updatedBySpName;
    private Boolean edited;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public Long getProblemId() { return problemId; }
    public void setProblemId(Long problemId) { this.problemId = problemId; }

    public String getProblemNumber() { return problemNumber; }
    public void setProblemNumber(String problemNumber) { this.problemNumber = problemNumber; }

    public String getNoteText() { return noteText; }
    public void setNoteText(String noteText) { this.noteText = noteText; }

    public Long getCreatedBySpId() { return createdBySpId; }
    public void setCreatedBySpId(Long createdBySpId) { this.createdBySpId = createdBySpId; }

    public String getCreatedBySpName() { return createdBySpName; }
    public void setCreatedBySpName(String createdBySpName) { this.createdBySpName = createdBySpName; }

    public Long getUpdatedBySpId() { return updatedBySpId; }
    public void setUpdatedBySpId(Long updatedBySpId) { this.updatedBySpId = updatedBySpId; }

    public String getUpdatedBySpName() { return updatedBySpName; }
    public void setUpdatedBySpName(String updatedBySpName) { this.updatedBySpName = updatedBySpName; }

    public Boolean getEdited() { return edited; }
    public void setEdited(Boolean edited) { this.edited = edited; }

    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }

    public LocalDateTime getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(LocalDateTime updatedAt) { this.updatedAt = updatedAt; }
}
