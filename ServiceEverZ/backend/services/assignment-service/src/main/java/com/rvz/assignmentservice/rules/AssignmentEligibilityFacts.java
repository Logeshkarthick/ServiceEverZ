package com.rvz.assignmentservice.rules;

/**
 * Fact object for one auto-assignment candidate. Rules mark eligible=false
 * (with a reason) to exclude a person from auto-assignment.
 *
 * Starts eligible=true so the "no rule fired" outcome for any candidate is
 * identical to the pre-Drools behavior (everyone active and not on leave
 * was eligible).
 */
public class AssignmentEligibilityFacts {

    // ---- INPUT ----
    private Long supportPersonId;
    private boolean onLeave;

    // ---- OUTPUT ----
    private boolean eligible = true;
    private String ineligibleReason;

    public AssignmentEligibilityFacts() {
    }

    public AssignmentEligibilityFacts(Long supportPersonId, boolean onLeave) {
        this.supportPersonId = supportPersonId;
        this.onLeave = onLeave;
    }

    public Long getSupportPersonId() {
        return supportPersonId;
    }

    public void setSupportPersonId(Long supportPersonId) {
        this.supportPersonId = supportPersonId;
    }

    public boolean isOnLeave() {
        return onLeave;
    }

    public void setOnLeave(boolean onLeave) {
        this.onLeave = onLeave;
    }

    public boolean isEligible() {
        return eligible;
    }

    public void setEligible(boolean eligible) {
        this.eligible = eligible;
    }

    public String getIneligibleReason() {
        return ineligibleReason;
    }

    public void setIneligibleReason(String ineligibleReason) {
        this.ineligibleReason = ineligibleReason;
    }
}
