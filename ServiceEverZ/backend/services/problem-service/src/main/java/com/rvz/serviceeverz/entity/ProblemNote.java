package com.rvz.serviceeverz.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;

import java.time.LocalDateTime;

/**
 * Internal note added by an ITSM Manager against a Problem record.
 * Used so the support team has a running, editable log of internal
 * observations that help drive the problem towards an efficient solution.
 */
@Entity
@Table(name = "problem_notes")
public class ProblemNote {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "problem_id", nullable = false)
    private Problem problem;

    /** The internal note content */
    @Column(columnDefinition = "TEXT", nullable = false)
    private String noteText;

    /** ID of the ITSM Manager who created this note */
    @Column(nullable = false)
    private Long createdBySpId;

    /** ID of the ITSM Manager who last edited this note (null if never edited) */
    private Long updatedBySpId;

    /** True once the note has been edited at least once */
    @Column(nullable = false)
    private Boolean edited = false;

    @Column(updatable = false)
    private LocalDateTime createdAt;

    private LocalDateTime updatedAt;

    @PrePersist
    public void onCreate() {
        this.createdAt = LocalDateTime.now();
        this.updatedAt = LocalDateTime.now();
    }

    @PreUpdate
    public void onUpdate() {
        this.updatedAt = LocalDateTime.now();
    }

    // ── Getters & Setters ─────────────────────────────────────────

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public Problem getProblem() { return problem; }
    public void setProblem(Problem problem) { this.problem = problem; }

    public String getNoteText() { return noteText; }
    public void setNoteText(String noteText) { this.noteText = noteText; }

    public Long getCreatedBySpId() { return createdBySpId; }
    public void setCreatedBySpId(Long createdBySpId) { this.createdBySpId = createdBySpId; }

    public Long getUpdatedBySpId() { return updatedBySpId; }
    public void setUpdatedBySpId(Long updatedBySpId) { this.updatedBySpId = updatedBySpId; }

    public Boolean getEdited() { return edited; }
    public void setEdited(Boolean edited) { this.edited = edited; }

    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }

    public LocalDateTime getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(LocalDateTime updatedAt) { this.updatedAt = updatedAt; }
}
