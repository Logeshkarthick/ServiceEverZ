package com.rvz.assignmentservice.solver;

import ai.timefold.solver.core.api.domain.entity.PlanningEntity;
import ai.timefold.solver.core.api.domain.lookup.PlanningId;
import ai.timefold.solver.core.api.domain.variable.PlanningVariable;

/**
 * Planning entity — one ticket that needs a technician assigned.
 * Used identically whether the solve covers a single ticket (#6 auto-assign,
 * reassignment-on-timeout) or a whole batch (#7 flood handling); the solver
 * doesn't distinguish the two, it just optimizes whatever list it's given.
 */
@PlanningEntity
public class PlanningTicket {

    @PlanningId
    private Long ticketId;

    private String priority;              // HIGH / MEDIUM / LOW
    private double slaMinutesRemaining;   // #8 — smaller = closer to breach = more urgent

    @PlanningVariable(valueRangeProviderRefs = "technicianRange")
    private Technician assignedTechnician;

    public PlanningTicket() {}

    public PlanningTicket(Long ticketId, String priority, double slaMinutesRemaining) {
        this.ticketId = ticketId;
        this.priority = priority;
        this.slaMinutesRemaining = slaMinutesRemaining;
    }

    public Long getTicketId() { return ticketId; }
    public void setTicketId(Long ticketId) { this.ticketId = ticketId; }

    public String getPriority() { return priority; }
    public void setPriority(String priority) { this.priority = priority; }

    public double getSlaMinutesRemaining() { return slaMinutesRemaining; }
    public void setSlaMinutesRemaining(double slaMinutesRemaining) { this.slaMinutesRemaining = slaMinutesRemaining; }

    public Technician getAssignedTechnician() { return assignedTechnician; }
    public void setAssignedTechnician(Technician assignedTechnician) { this.assignedTechnician = assignedTechnician; }
}
