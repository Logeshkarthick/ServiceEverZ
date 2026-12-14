package com.rvz.serviceeverz.enums;

/**
 * Status of a {@code FreezeWindowApprovalRequest} — driven by the
 * {@code freezeWindowApprovalProcess} jBPM process (see
 * resources/processes/freeze-window-approval-process.bpmn2).
 */
public enum FreezeApprovalStatus {
    PENDING_APPROVAL,
    APPROVED,
    REJECTED
}
