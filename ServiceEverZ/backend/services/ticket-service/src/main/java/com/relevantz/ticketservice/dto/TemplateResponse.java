package com.relevantz.ticketservice.dto;
 
import java.time.LocalDateTime;
 
import com.relevantz.ticketservice.model.TicketTemplate;
 
public class TemplateResponse {
 
    private Long templateId;
    private String templateName;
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
    private String description;
    private String location;
    private LocalDateTime createdAt;
 
    public TemplateResponse() {}
 
    public static TemplateResponse from(TicketTemplate t) {
        TemplateResponse r = new TemplateResponse();
        r.templateId = t.getTemplateId();
        r.templateName = t.getTemplateName();
        r.typeId = t.getTypeId();
        r.typeName = t.getTypeName();
        r.categoryId = t.getCategoryId();
        r.categoryName = t.getCategoryName();
        r.subCategoryId = t.getSubCategoryId();
        r.subCategoryName = t.getSubCategoryName();
        r.itemId = t.getItemId();
        r.itemName = t.getItemName();
        r.priorityId = t.getPriorityId();
        r.priorityName = t.getPriorityName();
        r.projectId = t.getProjectId();
        r.mobileNumber = t.getMobileNumber();
        r.description = t.getDescription();
        r.location = t.getLocation();
        r.createdAt = t.getCreatedAt();
        return r;
    }
 
    public Long getTemplateId()              { return templateId; }
    public void setTemplateId(Long v)        { this.templateId = v; }
    public String getTemplateName()          { return templateName; }
    public void setTemplateName(String v)    { this.templateName = v; }
    public Long getTypeId()                  { return typeId; }
    public void setTypeId(Long v)            { this.typeId = v; }
    public String getTypeName()              { return typeName; }
    public void setTypeName(String v)        { this.typeName = v; }
    public Long getCategoryId()              { return categoryId; }
    public void setCategoryId(Long v)        { this.categoryId = v; }
    public String getCategoryName()          { return categoryName; }
    public void setCategoryName(String v)    { this.categoryName = v; }
    public Long getSubCategoryId()           { return subCategoryId; }
    public void setSubCategoryId(Long v)     { this.subCategoryId = v; }
    public String getSubCategoryName()       { return subCategoryName; }
    public void setSubCategoryName(String v) { this.subCategoryName = v; }
    public Long getItemId()                  { return itemId; }
    public void setItemId(Long v)            { this.itemId = v; }
    public String getItemName()              { return itemName; }
    public void setItemName(String v)        { this.itemName = v; }
    public Long getPriorityId()              { return priorityId; }
    public void setPriorityId(Long v)        { this.priorityId = v; }
    public String getPriorityName()          { return priorityName; }
    public void setPriorityName(String v)    { this.priorityName = v; }
    public Long getProjectId()               { return projectId; }
    public void setProjectId(Long v)         { this.projectId = v; }
    public String getMobileNumber()          { return mobileNumber; }
    public void setMobileNumber(String v)    { this.mobileNumber = v; }
    public String getDescription()           { return description; }
    public void setDescription(String v)     { this.description = v; }
    public String getLocation()              { return location; }
    public void setLocation(String v)        { this.location = v; }
    public LocalDateTime getCreatedAt()      { return createdAt; }
    public void setCreatedAt(LocalDateTime v){ this.createdAt = v; }
}
 
 