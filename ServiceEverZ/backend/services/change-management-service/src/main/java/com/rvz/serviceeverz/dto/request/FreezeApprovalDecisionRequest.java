package com.rvz.serviceeverz.dto.request;

import jakarta.validation.constraints.NotNull;

import com.rvz.serviceeverz.enums.FreezeApprovalStatus;

public class FreezeApprovalDecisionRequest {
    @NotNull(message = "Deciding manager ID is required") private Long decidedByManagerId;
    /** Only APPROVED or REJECTED are accepted here; validated in the service. */
    @NotNull(message = "Decision is required") private FreezeApprovalStatus decision;
    private String comment;

    public FreezeApprovalDecisionRequest() {}
    public Long getDecidedByManagerId() { return decidedByManagerId; } public void setDecidedByManagerId(Long v) { decidedByManagerId = v; }
    public FreezeApprovalStatus getDecision() { return decision; } public void setDecision(FreezeApprovalStatus v) { decision = v; }
    public String getComment() { return comment; } public void setComment(String v) { comment = v; }
}
