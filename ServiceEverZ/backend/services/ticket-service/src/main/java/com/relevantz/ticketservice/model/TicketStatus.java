package com.relevantz.ticketservice.model;

public enum TicketStatus {
    OPEN,
    IN_PROGRESS,
    ON_HOLD,
    RESOLVED,
    CLOSED,
    REOPENED,
    CANCELLED,
    REJECTED,   // rejected by L1 / L2 / Resource Owner approver
    DRAFT,      // saved as draft, not yet submitted
    PENDING_USER_ACK,
    ASSIGNED ,
    L1_APPROVED,
    L2_APPROVED
    
}