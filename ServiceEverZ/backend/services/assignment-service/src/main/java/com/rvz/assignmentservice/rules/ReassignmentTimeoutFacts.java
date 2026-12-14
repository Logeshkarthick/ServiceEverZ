package com.rvz.assignmentservice.rules;

/**
 * Fact object for the acknowledgment-timeout decision that drives
 * checkAndReassignIfTimeout(). timeoutMinutes defaults to 30 — the exact
 * value hardcoded pre-Drools — so a ticket whose priority matches no rule
 * behaves identically to before.
 */
public class ReassignmentTimeoutFacts {

    // ---- INPUT ----
    private String priority;

    // ---- OUTPUT ----
    private int timeoutMinutes = 30;

    public ReassignmentTimeoutFacts() {
    }

    public ReassignmentTimeoutFacts(String priority) {
        this.priority = priority;
    }

    public String getPriority() {
        return priority;
    }

    public void setPriority(String priority) {
        this.priority = priority;
    }

    public int getTimeoutMinutes() {
        return timeoutMinutes;
    }

    public void setTimeoutMinutes(int timeoutMinutes) {
        this.timeoutMinutes = timeoutMinutes;
    }
}
