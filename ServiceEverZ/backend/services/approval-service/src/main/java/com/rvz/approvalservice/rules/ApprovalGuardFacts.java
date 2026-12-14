package com.rvz.approvalservice.rules;

/**
 * Fact object for the guard checks in processL1/processL2/processResourceOwner
 * that decide whether an approval action is even allowed to proceed right
 * now. Defaults to allowed=true / no reason, so a level with no matching
 * rule behaves identically to before (no guard was violated).
 *
 * One instance covers all three guard sites; only the fields relevant to
 * the level being checked need to be populated by the caller.
 */
public class ApprovalGuardFacts {

    // ---- INPUT ----
    private String level;              // "L1", "L2", "RESOURCE"
    private boolean requiresResourceApproval;
    private String l1Status;
    private String l2Status;
    private String resourceOwnerStatus;

    // ---- OUTPUT ----
    private boolean allowed = true;
    private String denialReason;

    public ApprovalGuardFacts() {
    }

    public ApprovalGuardFacts(String level, boolean requiresResourceApproval,
                               String l1Status, String l2Status, String resourceOwnerStatus) {
        this.level = level;
        this.requiresResourceApproval = requiresResourceApproval;
        this.l1Status = l1Status;
        this.l2Status = l2Status;
        this.resourceOwnerStatus = resourceOwnerStatus;
    }

    public String getLevel() {
        return level;
    }

    public void setLevel(String level) {
        this.level = level;
    }

    public boolean isRequiresResourceApproval() {
        return requiresResourceApproval;
    }

    public void setRequiresResourceApproval(boolean requiresResourceApproval) {
        this.requiresResourceApproval = requiresResourceApproval;
    }

    public String getL1Status() {
        return l1Status;
    }

    public void setL1Status(String l1Status) {
        this.l1Status = l1Status;
    }

    public String getL2Status() {
        return l2Status;
    }

    public void setL2Status(String l2Status) {
        this.l2Status = l2Status;
    }

    public String getResourceOwnerStatus() {
        return resourceOwnerStatus;
    }

    public void setResourceOwnerStatus(String resourceOwnerStatus) {
        this.resourceOwnerStatus = resourceOwnerStatus;
    }

    public boolean isAllowed() {
        return allowed;
    }

    public void setAllowed(boolean allowed) {
        this.allowed = allowed;
    }

    public String getDenialReason() {
        return denialReason;
    }

    public void setDenialReason(String denialReason) {
        this.denialReason = denialReason;
    }
}
