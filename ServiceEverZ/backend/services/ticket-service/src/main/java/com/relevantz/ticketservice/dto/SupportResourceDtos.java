package com.relevantz.ticketservice.dto;

import java.time.LocalDateTime;

import com.relevantz.ticketservice.model.ResourceStatus;

public class SupportResourceDtos {

    /** Request body to create a new support resource. */
    public static class CreateSupportResourceRequest {
        private Long userId;
        private String resourceName;
        private String employeeId;
        private String team;

        public Long getUserId() { return userId; }
        public void setUserId(Long userId) { this.userId = userId; }
        public String getResourceName() { return resourceName; }
        public void setResourceName(String resourceName) { this.resourceName = resourceName; }
        public String getEmployeeId() { return employeeId; }
        public void setEmployeeId(String employeeId) { this.employeeId = employeeId; }
        public String getTeam() { return team; }
        public void setTeam(String team) { this.team = team; }
    }

    /** Request body to change a resource's availability status. */
    public static class UpdateStatusRequest {
        private ResourceStatus status;
        private Long updatedBy;
        private String updatedByName;

        public ResourceStatus getStatus() { return status; }
        public void setStatus(ResourceStatus status) { this.status = status; }
        public Long getUpdatedBy() { return updatedBy; }
        public void setUpdatedBy(Long updatedBy) { this.updatedBy = updatedBy; }
        public String getUpdatedByName() { return updatedByName; }
        public void setUpdatedByName(String updatedByName) { this.updatedByName = updatedByName; }
    }

    /** Response shape returned to the frontend. */
    public static class SupportResourceResponse {
        private Long resourceId;
        private Long userId;
        private String resourceName;
        private String employeeId;
        private String team;
        private ResourceStatus status;
        private Long updatedBy;
        private String updatedByName;
        private LocalDateTime createdAt;
        private LocalDateTime updatedAt;

        public Long getResourceId() { return resourceId; }
        public void setResourceId(Long resourceId) { this.resourceId = resourceId; }
        public Long getUserId() { return userId; }
        public void setUserId(Long userId) { this.userId = userId; }
        public String getResourceName() { return resourceName; }
        public void setResourceName(String resourceName) { this.resourceName = resourceName; }
        public String getEmployeeId() { return employeeId; }
        public void setEmployeeId(String employeeId) { this.employeeId = employeeId; }
        public String getTeam() { return team; }
        public void setTeam(String team) { this.team = team; }
        public ResourceStatus getStatus() { return status; }
        public void setStatus(ResourceStatus status) { this.status = status; }
        public Long getUpdatedBy() { return updatedBy; }
        public void setUpdatedBy(Long updatedBy) { this.updatedBy = updatedBy; }
        public String getUpdatedByName() { return updatedByName; }
        public void setUpdatedByName(String updatedByName) { this.updatedByName = updatedByName; }
        public LocalDateTime getCreatedAt() { return createdAt; }
        public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }
        public LocalDateTime getUpdatedAt() { return updatedAt; }
        public void setUpdatedAt(LocalDateTime updatedAt) { this.updatedAt = updatedAt; }
    }
}
