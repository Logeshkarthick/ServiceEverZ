package com.relevantz.ticketservice.model;
 
import java.time.LocalDateTime;
 
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
 
/*
 * A template is always private to the requester who created it — templateId
 * lookups/deletes must be filtered by requesterId at the repository/service
 * layer so one user can never see or touch another user's templates.
 */
@Entity
@Table(name = "ticket_template")
public class TicketTemplate {
 
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long templateId;
 
    // ── Owner — templates are visible only to the requester who saved them ──
    private Long requesterId;
 
    private String templateName;
 
    // ── Service hierarchy (same shape as CreateTicketRequest) ───────────────
    private Long typeId;
    private String typeName;
 
    private Long categoryId;
    private String categoryName;
 
    private Long subCategoryId;
    private String subCategoryName;
 
    private Long itemId;
    private String itemName;
 
    private Long priorityId;
    private String priorityName;
 
    private Long projectId;
    private String mobileNumber;
 
    @Column(columnDefinition = "TEXT")
    private String description;
 
    private String location;
 
    private LocalDateTime createdAt;
 
    @PrePersist
    protected void onCreate() {
        this.createdAt = LocalDateTime.now();
    }
 
    public TicketTemplate() {}
 
    public Long getTemplateId()                    { return templateId; }
    public void setTemplateId(Long v)               { this.templateId = v; }
    public Long getRequesterId()                    { return requesterId; }
    public void setRequesterId(Long v)              { this.requesterId = v; }
    public String getTemplateName()                 { return templateName; }
    public void setTemplateName(String v)           { this.templateName = v; }
    public Long getTypeId()                         { return typeId; }
    public void setTypeId(Long v)                   { this.typeId = v; }
    public String getTypeName()                     { return typeName; }
    public void setTypeName(String v)                { this.typeName = v; }
    public Long getCategoryId()                     { return categoryId; }
    public void setCategoryId(Long v)               { this.categoryId = v; }
    public String getCategoryName()                 { return categoryName; }
    public void setCategoryName(String v)           { this.categoryName = v; }
    public Long getSubCategoryId()                  { return subCategoryId; }
    public void setSubCategoryId(Long v)            { this.subCategoryId = v; }
    public String getSubCategoryName()              { return subCategoryName; }
    public void setSubCategoryName(String v)        { this.subCategoryName = v; }
    public Long getItemId()                         { return itemId; }
    public void setItemId(Long v)                   { this.itemId = v; }
    public String getItemName()                     { return itemName; }
    public void setItemName(String v)               { this.itemName = v; }
    public Long getPriorityId()                     { return priorityId; }
    public void setPriorityId(Long v)               { this.priorityId = v; }
    public String getPriorityName()                 { return priorityName; }
    public void setPriorityName(String v)           { this.priorityName = v; }
    public Long getProjectId()                      { return projectId; }
    public void setProjectId(Long v)                { this.projectId = v; }
    public String getMobileNumber()                 { return mobileNumber; }
    public void setMobileNumber(String v)           { this.mobileNumber = v; }
    public String getDescription()                  { return description; }
    public void setDescription(String v)            { this.description = v; }
    public String getLocation()                     { return location; }
    public void setLocation(String v)               { this.location = v; }
    public LocalDateTime getCreatedAt()             { return createdAt; }
    public void setCreatedAt(LocalDateTime v)       { this.createdAt = v; }
}