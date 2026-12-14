package com.relevantz.ticketservice.dto;

import com.relevantz.ticketservice.model.CsatSurvey;
import jakarta.validation.constraints.*;

import java.time.LocalDateTime;
import java.util.List;

/**
 * DTOs for Sub-module 02 — Feedback (CSAT) — Updated version
 *
 * Changes:
 *  - SurveyTokenPayload now includes templateId, serviceTypeId, categoryId, subcategoryId
 *  - SubmitFeedbackRequest includes answersJson for dynamic question responses
 *  - CsatSurveyResponse includes answersJson for dashboard display
 */
public class CsatDtos {

    // ── Submit Feedback Request ───────────────────────────────────────────────

    public static class SubmitFeedbackRequest {

        private Long ticketId;
        private String ticketNumber;
        private String requesterName;
        private Long requesterUserId;
        private Long resolvedById;
        private String resolvedByName;
        private String categoryName;

        /** Overall rating (1–5 stars) — still required as the primary CSAT metric */
        @NotNull(message = "Rating is required")
        @Min(value = 1, message = "Rating must be at least 1")
        @Max(value = 5, message = "Rating must be at most 5")
        private Integer rating;

        private String comments;

        @NotNull
        private Boolean anonymous = false;

        /**
         * JSON string of dynamic answers: { "questionId": "answer value", ... }
         * Stored as TEXT in DB for template-specific analysis.
         */
        private String answersJson;

        // getters / setters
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
        public String getAnswersJson() { return answersJson; }
        public void setAnswersJson(String answersJson) { this.answersJson = answersJson; }
    }

    // ── Survey Response (for dashboard) ──────────────────────────────────────

    public static class CsatSurveyResponse {
        private Long surveyId;
        private Long ticketId;
        private String ticketNumber;
        private String requesterName;
        private Long resolvedById;
        private String resolvedByName;
        private String categoryName;
        private Integer rating;
        private String comments;
        private Boolean anonymous;
        private LocalDateTime submittedAt;
        private String answersJson; // NEW

        public static CsatSurveyResponse from(CsatSurvey s) {
            CsatSurveyResponse r = new CsatSurveyResponse();
            r.surveyId      = s.getSurveyId();
            r.ticketId      = s.getTicketId();
            r.ticketNumber  = s.getTicketNumber();
            r.requesterName = s.getRequesterName();
            r.resolvedById  = s.getResolvedById();
            r.resolvedByName = s.getResolvedByName();
            r.categoryName  = s.getCategoryName();
            r.rating        = s.getRating();
            r.comments      = s.getComments();
            r.anonymous     = s.getAnonymous();
            r.submittedAt   = s.getSubmittedAt();
            r.answersJson   = s.getAnswersJson();
            return r;
        }

        public Long getSurveyId() { return surveyId; }
        public Long getTicketId() { return ticketId; }
        public String getTicketNumber() { return ticketNumber; }
        public String getRequesterName() { return requesterName; }
        public Long getResolvedById() { return resolvedById; }
        public String getResolvedByName() { return resolvedByName; }
        public String getCategoryName() { return categoryName; }
        public Integer getRating() { return rating; }
        public String getComments() { return comments; }
        public Boolean getAnonymous() { return anonymous; }
        public LocalDateTime getSubmittedAt() { return submittedAt; }
        public String getAnswersJson() { return answersJson; }
    }

    // ── Dashboard Summary ─────────────────────────────────────────────────────

    public static class CsatDashboardSummary {
        private Double overallScore;
        private Long totalResponses;
        private List<CsatSurveyResponse> records;

        public CsatDashboardSummary(Double overallScore, Long totalResponses,
                                    List<CsatSurveyResponse> records) {
            this.overallScore   = overallScore;
            this.totalResponses = totalResponses;
            this.records        = records;
        }

        public Double getOverallScore() { return overallScore; }
        public Long getTotalResponses() { return totalResponses; }
        public List<CsatSurveyResponse> getRecords() { return records; }
    }

    // ── Survey Token Payload (decoded from feedback email link) ───────────────

    public static class SurveyTokenPayload {
        private Long ticketId;
        private String ticketNumber;
        private String requesterName;
        private Long requesterUserId;
        private Long resolvedById;
        private String resolvedByName;
        private String categoryName;
        private String requesterEmail;
        private Long templateId;     // NEW — which FeedbackTemplate to render
        private Long serviceTypeId;  // NEW — for template resolution fallback
        private Long categoryId;     // NEW
        private Long subcategoryId;  // NEW

        public Long getTicketId() { return ticketId; }
        public void setTicketId(Long ticketId) { this.ticketId = ticketId; }
        public String getTicketNumber() { return ticketNumber; }
        public void setTicketNumber(String ticketNumber) { this.ticketNumber = ticketNumber; }
        public String getRequesterName() { return requesterName; }
        public void setRequesterName(String requesterName) { this.requesterName = requesterName; }
        public Long getRequesterUserId() { return requesterUserId; }
        public void setRequesterUserId(Long v) { this.requesterUserId = v; }
        public Long getResolvedById() { return resolvedById; }
        public void setResolvedById(Long v) { this.resolvedById = v; }
        public String getResolvedByName() { return resolvedByName; }
        public void setResolvedByName(String v) { this.resolvedByName = v; }
        public String getCategoryName() { return categoryName; }
        public void setCategoryName(String v) { this.categoryName = v; }
        public String getRequesterEmail() { return requesterEmail; }
        public void setRequesterEmail(String v) { this.requesterEmail = v; }
        public Long getTemplateId() { return templateId; }
        public void setTemplateId(Long templateId) { this.templateId = templateId; }
        public Long getServiceTypeId() { return serviceTypeId; }
        public void setServiceTypeId(Long serviceTypeId) { this.serviceTypeId = serviceTypeId; }
        public Long getCategoryId() { return categoryId; }
        public void setCategoryId(Long categoryId) { this.categoryId = categoryId; }
        public Long getSubcategoryId() { return subcategoryId; }
        public void setSubcategoryId(Long subcategoryId) { this.subcategoryId = subcategoryId; }
    }
}
