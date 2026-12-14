package com.rvz.serviceeverz.dto.request;

import jakarta.validation.constraints.NotNull;
import java.time.LocalDateTime;

import com.rvz.serviceeverz.enums.FreezeReason;

public class FreezeWindowApprovalCreateRequest {
    @NotNull(message = "Reason is required") private FreezeReason reasonCode;
    // Required only when reasonCode == OTHER; validated in FreezeWindowApprovalServiceImpl.
    private String reasonDetail;
    @NotNull(message = "Freeze start is required") private LocalDateTime freezeStart;
    @NotNull(message = "Freeze end is required") private LocalDateTime freezeEnd;
    @NotNull(message = "Requesting manager ID is required") private Long requestedByManagerId;

    public FreezeWindowApprovalCreateRequest() {}
    public FreezeReason getReasonCode() { return reasonCode; } public void setReasonCode(FreezeReason v) { reasonCode = v; }
    public String getReasonDetail() { return reasonDetail; } public void setReasonDetail(String v) { reasonDetail = v; }
    public LocalDateTime getFreezeStart() { return freezeStart; } public void setFreezeStart(LocalDateTime v) { freezeStart = v; }
    public LocalDateTime getFreezeEnd() { return freezeEnd; } public void setFreezeEnd(LocalDateTime v) { freezeEnd = v; }
    public Long getRequestedByManagerId() { return requestedByManagerId; } public void setRequestedByManagerId(Long v) { requestedByManagerId = v; }
}
