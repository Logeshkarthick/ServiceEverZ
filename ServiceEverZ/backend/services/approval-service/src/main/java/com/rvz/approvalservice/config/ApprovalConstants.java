package com.rvz.approvalservice.config;

import java.util.List;

public final class ApprovalConstants {
    private ApprovalConstants() {}
    public static final String PENDING = "PENDING";
    public static final String APPROVED = "APPROVED";
    public static final String REJECTED = "REJECTED";
    public static final String L1_REJECTED = "L1_REJECTED";
    public static final String NOT_REQUIRED = "NOT_REQUIRED";
    public static final String APPROVAL_NOT_FOUND = "Approval record not found for ticketId: ";
    public static final List<String> REJECTION_REASONS = List.of(
            "Insufficient information provided",
            "Invalid or incorrect request",
            "Duplicate ticket",
            "Business justification is missing",
            "Required approval is missing",
            "User is not authorized for this request",
            "Policy or compliance violation",
            "Other"
    );
 
}
 