package com.rvz.serviceeverz.dto.response;

import java.time.LocalDateTime;

import com.rvz.serviceeverz.enums.FreezeApprovalStatus;
import com.rvz.serviceeverz.enums.FreezeReason;

public class FreezeWindowApprovalResponse {
    private Long id;
    private FreezeReason reasonCode;
    private String reasonLabel;
    private String reasonDetail;
    private LocalDateTime freezeStart;
    private LocalDateTime freezeEnd;
    private Long requestedByManagerId;
    private String requestedByManagerName;
    private FreezeApprovalStatus status;
    private Long decidedByManagerId;
    private String decidedByManagerName;
    private String decisionComment;
    private LocalDateTime decisionAt;
    private Long activatedFreezeWindowId;
    private LocalDateTime createdAt;

    public FreezeWindowApprovalResponse() {}

    public Long getId() { return id; } public void setId(Long v) { id = v; }
    public FreezeReason getReasonCode() { return reasonCode; } public void setReasonCode(FreezeReason v) { reasonCode = v; }
    public String getReasonLabel() { return reasonLabel; } public void setReasonLabel(String v) { reasonLabel = v; }
    public String getReasonDetail() { return reasonDetail; } public void setReasonDetail(String v) { reasonDetail = v; }
    public LocalDateTime getFreezeStart() { return freezeStart; } public void setFreezeStart(LocalDateTime v) { freezeStart = v; }
    public LocalDateTime getFreezeEnd() { return freezeEnd; } public void setFreezeEnd(LocalDateTime v) { freezeEnd = v; }
    public Long getRequestedByManagerId() { return requestedByManagerId; } public void setRequestedByManagerId(Long v) { requestedByManagerId = v; }
    public String getRequestedByManagerName() { return requestedByManagerName; } public void setRequestedByManagerName(String v) { requestedByManagerName = v; }
    public FreezeApprovalStatus getStatus() { return status; } public void setStatus(FreezeApprovalStatus v) { status = v; }
    public Long getDecidedByManagerId() { return decidedByManagerId; } public void setDecidedByManagerId(Long v) { decidedByManagerId = v; }
    public String getDecidedByManagerName() { return decidedByManagerName; } public void setDecidedByManagerName(String v) { decidedByManagerName = v; }
    public String getDecisionComment() { return decisionComment; } public void setDecisionComment(String v) { decisionComment = v; }
    public LocalDateTime getDecisionAt() { return decisionAt; } public void setDecisionAt(LocalDateTime v) { decisionAt = v; }
    public Long getActivatedFreezeWindowId() { return activatedFreezeWindowId; } public void setActivatedFreezeWindowId(Long v) { activatedFreezeWindowId = v; }
    public LocalDateTime getCreatedAt() { return createdAt; } public void setCreatedAt(LocalDateTime v) { createdAt = v; }
}
