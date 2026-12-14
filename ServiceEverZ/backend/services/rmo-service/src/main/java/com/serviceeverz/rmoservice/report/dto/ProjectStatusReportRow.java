package com.serviceeverz.rmoservice.report.dto;
 
import java.time.LocalDate;
import java.time.LocalDateTime;
 
public class ProjectStatusReportRow {
 
    private Long projectId;
    private String projectCode;
    private String projectName;
    private String client;
 
    private Long resourceOwnerId;
    private String resourceOwnerName;
 
    private Long l1ManagerId;
    private String l1ManagerName;
 
    private Long l2ManagerId;
    private String l2ManagerName;
 
    private String status;
    private String businessUnit;
    private String department;
 
    private LocalDate startDate;
    private LocalDate endDate;
    private Long durationDays;
 
    private int totalMembers;
    private int primaryMembers;
    private int secondaryMembers;
 
    private LocalDateTime createdDate;
    private LocalDateTime updatedDate;
 
    public ProjectStatusReportRow() {}
 
    public Long getProjectId() { return projectId; }
    public void setProjectId(Long projectId) { this.projectId = projectId; }
 
    public String getProjectCode() { return projectCode; }
    public void setProjectCode(String projectCode) { this.projectCode = projectCode; }
 
    public String getProjectName() { return projectName; }
    public void setProjectName(String projectName) { this.projectName = projectName; }
 
    public String getClient() { return client; }
    public void setClient(String client) { this.client = client; }
 
    public Long getResourceOwnerId() { return resourceOwnerId; }
    public void setResourceOwnerId(Long resourceOwnerId) { this.resourceOwnerId = resourceOwnerId; }
 
    public String getResourceOwnerName() { return resourceOwnerName; }
    public void setResourceOwnerName(String resourceOwnerName) { this.resourceOwnerName = resourceOwnerName; }
 
    public Long getL1ManagerId() { return l1ManagerId; }
    public void setL1ManagerId(Long l1ManagerId) { this.l1ManagerId = l1ManagerId; }
 
    public String getL1ManagerName() { return l1ManagerName; }
    public void setL1ManagerName(String l1ManagerName) { this.l1ManagerName = l1ManagerName; }
 
    public Long getL2ManagerId() { return l2ManagerId; }
    public void setL2ManagerId(Long l2ManagerId) { this.l2ManagerId = l2ManagerId; }
 
    public String getL2ManagerName() { return l2ManagerName; }
    public void setL2ManagerName(String l2ManagerName) { this.l2ManagerName = l2ManagerName; }
 
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
 
    public String getBusinessUnit() { return businessUnit; }
    public void setBusinessUnit(String businessUnit) { this.businessUnit = businessUnit; }
 
    public String getDepartment() { return department; }
    public void setDepartment(String department) { this.department = department; }
 
    public LocalDate getStartDate() { return startDate; }
    public void setStartDate(LocalDate startDate) { this.startDate = startDate; }
 
    public LocalDate getEndDate() { return endDate; }
    public void setEndDate(LocalDate endDate) { this.endDate = endDate; }
 
    public Long getDurationDays() { return durationDays; }
    public void setDurationDays(Long durationDays) { this.durationDays = durationDays; }
 
    public int getTotalMembers() { return totalMembers; }
    public void setTotalMembers(int totalMembers) { this.totalMembers = totalMembers; }
 
    public int getPrimaryMembers() { return primaryMembers; }
    public void setPrimaryMembers(int primaryMembers) { this.primaryMembers = primaryMembers; }
 
    public int getSecondaryMembers() { return secondaryMembers; }
    public void setSecondaryMembers(int secondaryMembers) { this.secondaryMembers = secondaryMembers; }
 
    public LocalDateTime getCreatedDate() { return createdDate; }
    public void setCreatedDate(LocalDateTime createdDate) { this.createdDate = createdDate; }
 
    public LocalDateTime getUpdatedDate() { return updatedDate; }
    public void setUpdatedDate(LocalDateTime updatedDate) { this.updatedDate = updatedDate; }
}
 