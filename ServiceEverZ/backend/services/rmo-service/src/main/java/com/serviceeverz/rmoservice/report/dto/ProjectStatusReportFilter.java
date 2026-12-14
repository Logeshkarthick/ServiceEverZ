package com.serviceeverz.rmoservice.report.dto;
 
import java.time.LocalDate;
 
public class ProjectStatusReportFilter {
 
    private String status;
    private String client;
    private Long resourceOwnerId;
    private Long l1ManagerId;
    private Long l2ManagerId;
    private String department;
    private String businessUnit;
    private LocalDate startDate;
    private LocalDate endDate;
    private String projectName;
 
    private int page = 0;
    private int size = 10;
    private String sortBy = "projectName";
    private String sortDir = "asc";
 
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
 
    public String getClient() { return client; }
    public void setClient(String client) { this.client = client; }
 
    public Long getResourceOwnerId() { return resourceOwnerId; }
    public void setResourceOwnerId(Long resourceOwnerId) { this.resourceOwnerId = resourceOwnerId; }
 
    public Long getL1ManagerId() { return l1ManagerId; }
    public void setL1ManagerId(Long l1ManagerId) { this.l1ManagerId = l1ManagerId; }
 
    public Long getL2ManagerId() { return l2ManagerId; }
    public void setL2ManagerId(Long l2ManagerId) { this.l2ManagerId = l2ManagerId; }
 
    public String getDepartment() { return department; }
    public void setDepartment(String department) { this.department = department; }
 
    public String getBusinessUnit() { return businessUnit; }
    public void setBusinessUnit(String businessUnit) { this.businessUnit = businessUnit; }
 
    public LocalDate getStartDate() { return startDate; }
    public void setStartDate(LocalDate startDate) { this.startDate = startDate; }
 
    public LocalDate getEndDate() { return endDate; }
    public void setEndDate(LocalDate endDate) { this.endDate = endDate; }
 
    public String getProjectName() { return projectName; }
    public void setProjectName(String projectName) { this.projectName = projectName; }
 
    public int getPage() { return page; }
    public void setPage(int page) { this.page = page; }
 
    public int getSize() { return size; }
    public void setSize(int size) { this.size = size; }
 
    public String getSortBy() { return sortBy; }
    public void setSortBy(String sortBy) { this.sortBy = sortBy; }
 
    public String getSortDir() { return sortDir; }
    public void setSortDir(String sortDir) { this.sortDir = sortDir; }
}
 