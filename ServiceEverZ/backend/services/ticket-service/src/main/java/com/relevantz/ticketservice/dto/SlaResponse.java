package com.relevantz.ticketservice.dto;

import java.time.LocalDateTime;

public class SlaResponse {

    private String policyName;
    private LocalDateTime deadline;
    private long remainingSeconds;
    private long totalSeconds;
    private boolean breached;

    public SlaResponse(String policyName, LocalDateTime deadline, long remainingSeconds, boolean breached2) {
        this(policyName, deadline, remainingSeconds, 0L, breached2);
    }

    // totalSeconds = full SLA window configured in the policy (used by the UI progress bar)
    public SlaResponse(String policyName, LocalDateTime deadline, long remainingSeconds,
                       long totalSeconds, boolean breached2) {
        this.policyName = policyName;
        this.deadline = deadline;
        this.remainingSeconds = remainingSeconds;
        this.totalSeconds = totalSeconds;
        this.breached = remainingSeconds < 0;
    }

    public long getTotalSeconds() { return totalSeconds; }

    public String getPolicyName() { return policyName; }
    public LocalDateTime getDeadline() { return deadline; }
    public long getRemainingSeconds() { return remainingSeconds; }
    public boolean isBreached() { return breached; }
}
