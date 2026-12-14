package com.rvz.serviceeverz.dto.request;

import jakarta.validation.constraints.NotNull;

/**
 * Resolves a ChangePlan that is parked in FREEZE_CONFLICT status — i.e. the jBPM CAB
 * process's "FreezeConflictCheck" node detected an overlap with a declared freeze window
 * and routed the process to its "Manual Override" wait node.
 */
public class ManualOverrideDecisionRequest {
    @NotNull(message = "Manager ID is required") private Long managerId;
    /** true = proceed with the change despite the freeze window; false = cancel it. */
    @NotNull(message = "proceed is required") private Boolean proceed;
    private String comment;

    public ManualOverrideDecisionRequest() {}
    public Long getManagerId() { return managerId; } public void setManagerId(Long v) { managerId = v; }
    public Boolean getProceed() { return proceed; } public void setProceed(Boolean v) { proceed = v; }
    public String getComment() { return comment; } public void setComment(String v) { comment = v; }
}
