package com.relevantz.ticketservice.model;

import jakarta.persistence.*;
import java.time.LocalDateTime;

/**
 * Stores CSAT feedback submitted by users after ticket closure.
 *
 * Updated: added answersJson column to store dynamic template question answers.
 */
@Entity
@Table(name = "csat_survey",
       uniqueConstraints = @UniqueConstraint(columnNames = "ticket_id"))
public class CsatSurvey {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long surveyId;

    @Column(name = "ticket_id")
    private Long ticketId;

    @Column(name = "ticket_number")
    private String ticketNumber;

    @Column(name = "requester_name")
    private String requesterName;

    @Column(name = "requester_user_id")
    private Long requesterUserId;

    @Column(name = "resolved_by_id")
    private Long resolvedById;

    @Column(name = "resolved_by_name")
    private String resolvedByName;

    @Column(name = "category_name")
    private String categoryName;

    /** 1–5 overall CSAT score — primary metric */
    @Column(name = "rating")
    private Integer rating;

    @Column(columnDefinition = "TEXT")
    private String comments;

    @Column(name = "is_anonymous", nullable = false)
    private Boolean anonymous = false;

    @Column(name = "submitted_at", nullable = false, updatable = false)
    private LocalDateTime submittedAt;

    @Column(name = "survey_sent", nullable = false)
    private Boolean surveySent = false;

    /**
     * NEW: JSON map of dynamic template question answers.
     * Format: { "questionId": "answer value", ... }
     * Null if submitted before template feature was added.
     */
    @Column(name = "answers_json", columnDefinition = "TEXT")
    private String answersJson;

    @PrePersist
    public void onCreate() {
        this.submittedAt = LocalDateTime.now();
    }

    // ── Getters / Setters ──────────────────────────────────────────────────────

    public Long getSurveyId() { return surveyId; }
    public void setSurveyId(Long surveyId) { this.surveyId = surveyId; }

    public Long getTicketId() { return ticketId; }
    public void setTicketId(Long ticketId) { this.ticketId = ticketId; }

    public String getTicketNumber() { return ticketNumber; }
    public void setTicketNumber(String ticketNumber) { this.ticketNumber = ticketNumber; }

    public String getRequesterName() { return requesterName; }
    public void setRequesterName(String requesterName) { this.requesterName = requesterName; }

    public Long getRequesterUserId() { return requesterUserId; }
    public void setRequesterUserId(Long requesterUserId) { this.requesterUserId = requesterUserId; }

    public Long getResolvedById() { return resolvedById; }
    public void setResolvedById(Long resolvedById) { this.resolvedById = resolvedById; }

    public String getResolvedByName() { return resolvedByName; }
    public void setResolvedByName(String resolvedByName) { this.resolvedByName = resolvedByName; }

    public String getCategoryName() { return categoryName; }
    public void setCategoryName(String categoryName) { this.categoryName = categoryName; }

    public Integer getRating() { return rating; }
    public void setRating(Integer rating) { this.rating = rating; }

    public String getComments() { return comments; }
    public void setComments(String comments) { this.comments = comments; }

    public Boolean getAnonymous() { return anonymous; }
    public void setAnonymous(Boolean anonymous) { this.anonymous = anonymous; }

    public LocalDateTime getSubmittedAt() { return submittedAt; }
    public void setSubmittedAt(LocalDateTime submittedAt) { this.submittedAt = submittedAt; }

    public Boolean getSurveySent() { return surveySent; }
    public void setSurveySent(Boolean surveySent) { this.surveySent = surveySent; }

    public String getAnswersJson() { return answersJson; }
    public void setAnswersJson(String answersJson) { this.answersJson = answersJson; }
}
