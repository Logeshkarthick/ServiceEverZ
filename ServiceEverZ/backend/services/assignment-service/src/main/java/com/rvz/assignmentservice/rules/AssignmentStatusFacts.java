package com.rvz.assignmentservice.rules;

/**
 * Fact object for the small status/gating decisions inside triggerAssignment
 * and addSupportPersonnelCapacity. Every default below matches the exact
 * pre-Drools hardcoded outcome, so a candidate matching no rule behaves
 * identically to before.
 */
public class AssignmentStatusFacts {

    // ---- INPUT ----
    private boolean manual;
    private String ticketType;
    private boolean capacityEntryExists;

    // ---- OUTPUT: initial assignment status/timestamps ----
    // Defaults mirror: isManual ? STATUS_OPEN : STATUS_ASSIGNED
    private String status = "ASSIGNED";
    private boolean acknowledgedNow;

    // ---- OUTPUT: whether to push the assignee update to ticket-service ----
    // Default mirrors: isManual && "SERVICE".equals(ticketType)
    private boolean shouldUpdateTicketAssignee;

    // ---- OUTPUT: whether a new capacity entry should be created ----
    // Default mirrors: !exists
    private boolean shouldCreateCapacityEntry = true;

    public AssignmentStatusFacts() {
    }

    /** For the triggerAssignment status/notify decision. */
    public AssignmentStatusFacts(boolean manual, String ticketType) {
        this.manual = manual;
        this.ticketType = ticketType;
    }

    /** For the addSupportPersonnelCapacity duplicate-check decision. */
    public static AssignmentStatusFacts forCapacityCheck(boolean capacityEntryExists) {
        AssignmentStatusFacts f = new AssignmentStatusFacts();
        f.capacityEntryExists = capacityEntryExists;
        return f;
    }

    public boolean isManual() {
        return manual;
    }

    public void setManual(boolean manual) {
        this.manual = manual;
    }

    public String getTicketType() {
        return ticketType;
    }

    public void setTicketType(String ticketType) {
        this.ticketType = ticketType;
    }

    public boolean isCapacityEntryExists() {
        return capacityEntryExists;
    }

    public void setCapacityEntryExists(boolean capacityEntryExists) {
        this.capacityEntryExists = capacityEntryExists;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public boolean isAcknowledgedNow() {
        return acknowledgedNow;
    }

    public void setAcknowledgedNow(boolean acknowledgedNow) {
        this.acknowledgedNow = acknowledgedNow;
    }

    public boolean isShouldUpdateTicketAssignee() {
        return shouldUpdateTicketAssignee;
    }

    public void setShouldUpdateTicketAssignee(boolean shouldUpdateTicketAssignee) {
        this.shouldUpdateTicketAssignee = shouldUpdateTicketAssignee;
    }

    public boolean isShouldCreateCapacityEntry() {
        return shouldCreateCapacityEntry;
    }

    public void setShouldCreateCapacityEntry(boolean shouldCreateCapacityEntry) {
        this.shouldCreateCapacityEntry = shouldCreateCapacityEntry;
    }
}
