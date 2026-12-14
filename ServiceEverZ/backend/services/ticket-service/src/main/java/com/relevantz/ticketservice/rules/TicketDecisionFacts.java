package com.relevantz.ticketservice.rules;

import java.util.ArrayList;
import java.util.List;

import com.relevantz.ticketservice.model.ApprovalLevel;
import com.relevantz.ticketservice.model.Priority;

/**
 * Fact object passed into the Drools session for ticket decisioning.
 *
 * INPUT fields are populated by the caller before firing the rules.
 * OUTPUT fields are populated by the rules themselves and read back
 * by the caller after {@code fireAllRules()}.
 *
 * Kept as a single mutable fact (rather than several) so all ticket-creation
 * rules can share one working-memory object and interact if needed later
 * (e.g. a future rule that changes SLA hours based on requiresResourceApproval).
 */
public class TicketDecisionFacts {

    // ---- INPUT ----
    private Priority priority;
    private String itemName;

    // ---- OUTPUT: SLA ----
    private int slaHours = 24; // safe default if no rule matches

    // ---- OUTPUT: Approval routing ----
    private boolean requiresResourceApproval;
    private final List<ApprovalLevel> approvalLevels = new ArrayList<>();

    public TicketDecisionFacts() {
    }

    public TicketDecisionFacts(Priority priority, String itemName) {
        this.priority = priority;
        this.itemName = itemName;
    }

    public Priority getPriority() {
        return priority;
    }

    public void setPriority(Priority priority) {
        this.priority = priority;
    }

    public String getItemName() {
        return itemName;
    }

    public void setItemName(String itemName) {
        this.itemName = itemName;
    }

    public int getSlaHours() {
        return slaHours;
    }

    public void setSlaHours(int slaHours) {
        this.slaHours = slaHours;
    }

    public boolean isRequiresResourceApproval() {
        return requiresResourceApproval;
    }

    public void setRequiresResourceApproval(boolean requiresResourceApproval) {
        this.requiresResourceApproval = requiresResourceApproval;
    }

    public List<ApprovalLevel> getApprovalLevels() {
        return approvalLevels;
    }

    public void addApprovalLevel(ApprovalLevel level) {
        if (!approvalLevels.contains(level)) {
            approvalLevels.add(level);
        }
    }
}
