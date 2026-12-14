package com.rvz.approvalservice.rules;

/**
 * Fact object for the SLA-minutes decision that used to be a hardcoded
 * switch in ApprovalServiceImpl#triggerAssignmentAndSla. Defaults to
 * 1440 (the old switch's "default" arm) so an unrecognized/missing
 * priority behaves identically to before.
 */
public class SlaMinutesFacts {

    // ---- INPUT ----
    private String priority;

    // ---- OUTPUT ----
    private long slaMinutes = 1440L;

    public SlaMinutesFacts() {
    }

    public SlaMinutesFacts(String priority) {
        this.priority = priority;
    }

    public String getPriority() {
        return priority;
    }

    public void setPriority(String priority) {
        this.priority = priority;
    }

    public long getSlaMinutes() {
        return slaMinutes;
    }

    public void setSlaMinutes(long slaMinutes) {
        this.slaMinutes = slaMinutes;
    }
}
