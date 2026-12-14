package com.rvz.approvalservice.rules;

import com.rvz.approvalservice.entity.TicketStatus;

/**
 * Fact object for the history-status lookup in ApprovalServiceImpl#processApproval:
 * given the approval level acted on and whether it was a rejection, decide
 * which TicketStatus gets written to ticket history. Defaults to OPEN,
 * matching the old switch's "default" arm.
 */
public class HistoryStatusFacts {

    // ---- INPUT ----
    private String level;      // "L1", "L2", "RESOURCE"
    private boolean rejected;

    // ---- OUTPUT ----
    private TicketStatus historyStatus = TicketStatus.OPEN;

    public HistoryStatusFacts() {
    }

    public HistoryStatusFacts(String level, boolean rejected) {
        this.level = level;
        this.rejected = rejected;
    }

    public String getLevel() {
        return level;
    }

    public void setLevel(String level) {
        this.level = level;
    }

    public boolean isRejected() {
        return rejected;
    }

    public void setRejected(boolean rejected) {
        this.rejected = rejected;
    }

    public TicketStatus getHistoryStatus() {
        return historyStatus;
    }

    public void setHistoryStatus(TicketStatus historyStatus) {
        this.historyStatus = historyStatus;
    }
}
