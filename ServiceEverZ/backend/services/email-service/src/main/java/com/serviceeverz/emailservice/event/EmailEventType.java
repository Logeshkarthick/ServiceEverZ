package com.serviceeverz.emailservice.event;

/**
 * Every kind of email the ServiceEverZ email-automation workflow can send.
 * <p>
 * This enum is intentionally duplicated (identical names) across
 * ticket-service, approval-service, assignment-service and email-service —
 * these are independent Maven modules with no shared library, matching the
 * existing convention already used for EmailRequest/MailClient. Keep the
 * constant names in sync across all four copies when adding new event types.
 */
public enum EmailEventType {
    TICKET_CREATED,
    TICKET_DRAFT_SUBMITTED,
    TICKET_ASSIGNED,
    TICKET_REASSIGNED,
    ASSIGNMENT_ACKNOWLEDGED,
    ASSIGNMENT_ESCALATED,
    TICKET_RESOLVED,
    TICKET_CLOSED,
    TICKET_REOPENED,
    TICKET_ACKNOWLEDGED,
    L1_APPROVAL_REQUESTED,
    L1_APPROVED,
    L1_REJECTED,
    L1_NEED_INFO,
    L2_APPROVAL_REQUESTED,
    L2_APPROVED,
    L2_REJECTED,
    L2_NEED_INFO,
    RESOURCE_OWNER_APPROVAL_REQUESTED,
    RESOURCE_OWNER_APPROVED,
    RESOURCE_OWNER_REJECTED,
    RESOURCE_OWNER_NEED_INFO,
    TICKET_FULLY_APPROVED,
    APPROVAL_REMINDER,
    OTP_VERIFICATION,
    TEMP_PASSWORD,
    GENERIC
}
