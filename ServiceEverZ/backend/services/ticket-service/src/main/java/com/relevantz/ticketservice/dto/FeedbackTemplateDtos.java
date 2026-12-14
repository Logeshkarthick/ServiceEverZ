package com.relevantz.ticketservice.dto;

import com.relevantz.ticketservice.model.FeedbackTemplate;
import jakarta.validation.constraints.NotBlank;

import java.time.LocalDateTime;
import java.util.List;

/**
 * DTOs for Feedback Template management (ITSM Manager).
 */
public class FeedbackTemplateDtos {

    // ── Question definition (embedded in template) ─────────────────────────────

    /**
     * Represents a single custom question in a feedback template.
     * questionType: RATING | TEXT | YES_NO | MULTIPLE_CHOICE
     */
    public static class QuestionDto {
        private String id;           // UUID-like string for stable frontend keying
        private String questionText;
        private String questionType; // RATING | TEXT | YES_NO | MULTIPLE_CHOICE
        private Boolean required;
        private List<String> options; // Only used when questionType = MULTIPLE_CHOICE
        private Integer order;

        public String getId() { return id; }
        public void setId(String id) { this.id = id; }

        public String getQuestionText() { return questionText; }
        public void setQuestionText(String questionText) { this.questionText = questionText; }

        public String getQuestionType() { return questionType; }
        public void setQuestionType(String questionType) { this.questionType = questionType; }

        public Boolean getRequired() { return required; }
        public void setRequired(Boolean required) { this.required = required; }

        public List<String> getOptions() { return options; }
        public void setOptions(List<String> options) { this.options = options; }

        public Integer getOrder() { return order; }
        public void setOrder(Integer order) { this.order = order; }
    }

    // ── Create / Update Request ────────────────────────────────────────────────

    public static class FeedbackTemplateRequest {

        @NotBlank(message = "Template name is required")
        private String templateName;

        /** Service catalog scoping — all optional */
        private Long serviceTypeId;
        private String serviceTypeName;
        private Long categoryId;
        private String categoryName;
        private Long subcategoryId;
        private String subcategoryName;

        private Boolean active = true;

        /** List of custom questions defining this feedback form */
        private List<QuestionDto> questions;

        public String getTemplateName() { return templateName; }
        public void setTemplateName(String templateName) { this.templateName = templateName; }

        public Long getServiceTypeId() { return serviceTypeId; }
        public void setServiceTypeId(Long serviceTypeId) { this.serviceTypeId = serviceTypeId; }

        public String getServiceTypeName() { return serviceTypeName; }
        public void setServiceTypeName(String serviceTypeName) { this.serviceTypeName = serviceTypeName; }

        public Long getCategoryId() { return categoryId; }
        public void setCategoryId(Long categoryId) { this.categoryId = categoryId; }

        public String getCategoryName() { return categoryName; }
        public void setCategoryName(String categoryName) { this.categoryName = categoryName; }

        public Long getSubcategoryId() { return subcategoryId; }
        public void setSubcategoryId(Long subcategoryId) { this.subcategoryId = subcategoryId; }

        public String getSubcategoryName() { return subcategoryName; }
        public void setSubcategoryName(String subcategoryName) { this.subcategoryName = subcategoryName; }

        public Boolean getActive() { return active; }
        public void setActive(Boolean active) { this.active = active; }

        public List<QuestionDto> getQuestions() { return questions; }
        public void setQuestions(List<QuestionDto> questions) { this.questions = questions; }
    }

    // ── Response ───────────────────────────────────────────────────────────────

    public static class FeedbackTemplateResponse {
        private Long templateId;
        private String templateName;
        private Long serviceTypeId;
        private String serviceTypeName;
        private Long categoryId;
        private String categoryName;
        private Long subcategoryId;
        private String subcategoryName;
        private Boolean active;
        private LocalDateTime createdAt;
        private LocalDateTime updatedAt;
        private List<QuestionDto> questions;

        public static FeedbackTemplateResponse from(FeedbackTemplate t,
                                                     List<QuestionDto> questions) {
            FeedbackTemplateResponse r = new FeedbackTemplateResponse();
            r.templateId      = t.getTemplateId();
            r.templateName    = t.getTemplateName();
            r.serviceTypeId   = t.getServiceTypeId();
            r.serviceTypeName = t.getServiceTypeName();
            r.categoryId      = t.getCategoryId();
            r.categoryName    = t.getCategoryName();
            r.subcategoryId   = t.getSubcategoryId();
            r.subcategoryName = t.getSubcategoryName();
            r.active          = t.getActive();
            r.createdAt       = t.getCreatedAt();
            r.updatedAt       = t.getUpdatedAt();
            r.questions       = questions;
            return r;
        }

        public Long getTemplateId() { return templateId; }
        public String getTemplateName() { return templateName; }
        public Long getServiceTypeId() { return serviceTypeId; }
        public String getServiceTypeName() { return serviceTypeName; }
        public Long getCategoryId() { return categoryId; }
        public String getCategoryName() { return categoryName; }
        public Long getSubcategoryId() { return subcategoryId; }
        public String getSubcategoryName() { return subcategoryName; }
        public Boolean getActive() { return active; }
        public LocalDateTime getCreatedAt() { return createdAt; }
        public LocalDateTime getUpdatedAt() { return updatedAt; }
        public List<QuestionDto> getQuestions() { return questions; }
    }
}
