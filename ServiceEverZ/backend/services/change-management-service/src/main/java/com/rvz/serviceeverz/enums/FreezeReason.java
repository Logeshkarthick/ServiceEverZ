package com.rvz.serviceeverz.enums;

/**
 * Predefined master-data list of reasons an ITSM Manager can select when
 * declaring a Change Freeze Window. Mirrors the dropdown options exposed to
 * the frontend (see src/constants/freezeReasons.js) so that the value chosen
 * in the UI is always one of a controlled, validated set instead of free text.
 */
public enum FreezeReason {
    PLANNED_MAINTENANCE("Planned Maintenance"),
    MAJOR_RELEASE_DEPLOYMENT("Major Release / Deployment"),
    YEAR_END_FREEZE("Year-End Freeze"),
    HOLIDAY_PERIOD("Holiday Period"),
    PEAK_BUSINESS_PERIOD("Peak Business Period"),
    INFRASTRUCTURE_UPGRADE("Infrastructure Upgrade"),
    SECURITY_PATCHING("Security Patching"),
    NETWORK_MAINTENANCE("Network Maintenance"),
    COMPLIANCE_AUDIT_PERIOD("Compliance / Audit Period"),
    DISASTER_RECOVERY_TESTING("Disaster Recovery Testing"),
    OTHER("Other (please specify)");

    private final String label;

    FreezeReason(String label) { this.label = label; }

    public String getLabel() { return label; }
}
