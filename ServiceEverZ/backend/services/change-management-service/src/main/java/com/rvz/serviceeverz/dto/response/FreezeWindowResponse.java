package com.rvz.serviceeverz.dto.response;
import java.time.LocalDateTime;

import com.rvz.serviceeverz.enums.FreezeReason;
 
public class FreezeWindowResponse {
    private Long id;
    private Long createdByManagerId;
    private String createdByManagerName;
    private FreezeReason reasonCode;
    private String reasonLabel;
    private String reasonDetail;
    private LocalDateTime freezeStart;
    private LocalDateTime freezeEnd;
    private LocalDateTime createdAt;
    private Boolean notificationSent;
 
    public FreezeWindowResponse() {}
 
    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
 
    public Long getCreatedByManagerId() { return createdByManagerId; }
    public void setCreatedByManagerId(Long createdByManagerId) { this.createdByManagerId = createdByManagerId; }
 
    public String getCreatedByManagerName() { return createdByManagerName; }
    public void setCreatedByManagerName(String createdByManagerName) { this.createdByManagerName = createdByManagerName; }
 
    public FreezeReason getReasonCode() { return reasonCode; }
    public void setReasonCode(FreezeReason reasonCode) { this.reasonCode = reasonCode; }

    public String getReasonLabel() { return reasonLabel; }
    public void setReasonLabel(String reasonLabel) { this.reasonLabel = reasonLabel; }

    public String getReasonDetail() { return reasonDetail; }
    public void setReasonDetail(String reasonDetail) { this.reasonDetail = reasonDetail; }
 
    public LocalDateTime getFreezeStart() { return freezeStart; }
    public void setFreezeStart(LocalDateTime freezeStart) { this.freezeStart = freezeStart; }
 
    public LocalDateTime getFreezeEnd() { return freezeEnd; }
    public void setFreezeEnd(LocalDateTime freezeEnd) { this.freezeEnd = freezeEnd; }
 
    public Boolean getNotificationSent() { return notificationSent; }
    public void setNotificationSent(Boolean notificationSent) { this.notificationSent = notificationSent; }
 
    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }
}
 