package com.rvz.approvalservice.entity;

public enum TicketStatus {
    OPEN,
    IN_PROGRESS,
    ON_HOLD,
    RESOLVED,
    CLOSED,
    REOPENED,
    CANCELLED,
    REJECTED,   // set when L1 / L2 / Resource Owner rejects the ticket (was CANCELLED)
    DRAFT,      // ticket saved as draft, not yet submitted for approval
    PENDING_USER_ACK,
    ASSIGNED,
    L1_APPROVED,
    L2_APPROVED// used in ticket_history only — not set on the ticket itself

}