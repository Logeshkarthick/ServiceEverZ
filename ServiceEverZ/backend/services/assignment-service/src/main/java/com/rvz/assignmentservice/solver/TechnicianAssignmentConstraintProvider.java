package com.rvz.assignmentservice.solver;

import ai.timefold.solver.core.api.score.buildin.hardsoft.HardSoftScore;
import ai.timefold.solver.core.api.score.stream.Constraint;
import ai.timefold.solver.core.api.score.stream.ConstraintCollectors;
import ai.timefold.solver.core.api.score.stream.ConstraintFactory;
import ai.timefold.solver.core.api.score.stream.ConstraintProvider;

/**
 * Encodes all three use cases as constraints on the same model:
 *
 *  - #6 Auto-assign best technician: every solve — single ticket or batch —
 *    goes through balanceWorkload(), so the technician with the lowest
 *    projected load after the whole batch is preferred, not just the lowest
 *    load right now.
 *  - #7 Handle a flood of tickets: nothing flood-specific here — the same
 *    constraints just get evaluated across every ticket in the batch at
 *    once instead of one at a time, which is what makes it a joint solve.
 *  - #8 SLA-aware prioritization: prioritizeUrgentTickets() rewards pairing
 *    a ticket closer to SLA breach with a technician who has a lower
 *    starting workload, ahead of less-urgent tickets competing for the
 *    same technician.
 */
public class TechnicianAssignmentConstraintProvider implements ConstraintProvider {

    @Override
    public Constraint[] defineConstraints(ConstraintFactory factory) {
        return new Constraint[] {
                everyTicketMustBeAssigned(factory),
                balanceWorkload(factory),
                prioritizeUrgentTickets(factory)
        };
    }

    // Hard — guards against an infeasible/empty technician pool leaving a ticket unassigned.
    private Constraint everyTicketMustBeAssigned(ConstraintFactory factory) {
        return factory.forEach(PlanningTicket.class)
                .filter(t -> t.getAssignedTechnician() == null)
                .penalize(HardSoftScore.ONE_HARD)
                .asConstraint("Every ticket must be assigned");
    }

    // Soft — #6/#7: minimize workload imbalance across technicians after this
    // solve's tickets land, instead of only looking at who is least loaded
    // right now (which is all plain round-robin could do one ticket at a time).
    private Constraint balanceWorkload(ConstraintFactory factory) {
        return factory.forEach(PlanningTicket.class)
                .filter(t -> t.getAssignedTechnician() != null)
                .groupBy(PlanningTicket::getAssignedTechnician, ConstraintCollectors.count())
                .penalize(HardSoftScore.ONE_SOFT, (technician, count) -> {
                    int projectedLoad = technician.getCurrentWorkload() + count;
                    return projectedLoad * projectedLoad;
                })
                .asConstraint("Balance technician workload");
    }

    // Soft — #8: a ticket with less SLA time remaining should preferentially
    // get a lightly-loaded technician over a ticket that isn't close to
    // breaching yet, whenever both are competing for the same solve.
    private Constraint prioritizeUrgentTickets(ConstraintFactory factory) {
        return factory.forEach(PlanningTicket.class)
                .filter(t -> t.getAssignedTechnician() != null)
                .penalize(HardSoftScore.ONE_SOFT,
                        t -> urgencyWeight(t) * t.getAssignedTechnician().getCurrentWorkload())
                .asConstraint("SLA-aware urgency prioritization");
    }

    private int urgencyWeight(PlanningTicket t) {
        double minutes = t.getSlaMinutesRemaining();
        if (minutes <= 0) return 100;
        if (minutes <= 30) return 50;
        if (minutes <= 60) return 25;
        if (minutes <= 120) return 10;
        return 1;
    }
}
