package com.rvz.serviceeverz.enums;
public enum ChangeStatus {
    DRAFT,
    PENDING_APPROVAL,
    APPROVED,
    REJECTED,
    REVISION_REQUESTED,
    CANCELLED,
    /** Manager approved, but the jBPM Freeze-Window Conflict Check node detected an
     *  overlap with an active/declared freeze window; the CAB process is now parked at
     *  its "Manual Override" node awaiting a human decision (proceed anyway / cancel). */
    FREEZE_CONFLICT,
    /** CAB process has passed the (optional) manual-override step and is now parked at
     *  the "Implement" node, waiting for the SP to confirm implementation is complete. */
    IMPLEMENTED,
    /** CAB process has reached its "Close" node and completed. Terminal state. */
    CLOSED
}
