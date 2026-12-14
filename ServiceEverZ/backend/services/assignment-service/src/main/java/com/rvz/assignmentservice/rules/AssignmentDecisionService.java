package com.rvz.assignmentservice.rules;

import org.kie.api.runtime.KieContainer;
import org.kie.api.runtime.KieSession;
import org.springframework.stereotype.Service;

/**
 * Entry point for assignment decision-making previously hardcoded in
 * AssignmentServiceImpl: on-leave eligibility filtering, the
 * acknowledgment-reassignment timeout, and the small status/gating
 * decisions around creating and updating assignments.
 *
 * A fresh, short-lived KieSession is opened per call so this is safe to
 * use concurrently across requests.
 */
@Service
public class AssignmentDecisionService {

    private final KieContainer kieContainer;

    public AssignmentDecisionService(KieContainer kieContainer) {
        this.kieContainer = kieContainer;
    }

    /**
     * Returns true if the given candidate is eligible for auto-assignment.
     * Mirrors the old "!onLeaveIds.contains(personId)" filter exactly.
     */
    public boolean isEligibleForAutoAssignment(Long supportPersonId, boolean onLeave) {
        AssignmentEligibilityFacts facts = new AssignmentEligibilityFacts(supportPersonId, onLeave);

        KieSession session = kieContainer.newKieSession();
        try {
            session.insert(facts);
            session.fireAllRules();
        } finally {
            session.dispose();
        }
        return facts.isEligible();
    }

    /**
     * Returns the acknowledgment timeout, in minutes, for the given
     * ticket priority. Defaults to 30 (the old hardcoded value) when no
     * rule matches.
     */
    public int reassignmentTimeoutMinutes(String priority) {
        ReassignmentTimeoutFacts facts = new ReassignmentTimeoutFacts(priority);

        KieSession session = kieContainer.newKieSession();
        try {
            session.insert(facts);
            session.fireAllRules();
        } finally {
            session.dispose();
        }
        return facts.getTimeoutMinutes();
    }

    /**
     * Returns the initial status/ack-timestamp and ticket-service update
     * decision for a new assignment. Mirrors:
     *   status  = isManual ? STATUS_OPEN : STATUS_ASSIGNED
     *   ackNow  = isManual
     *   pushUpdate = isManual && "SERVICE".equals(ticketType)
     */
    public AssignmentStatusFacts evaluateNewAssignmentStatus(boolean manual, String ticketType) {
        AssignmentStatusFacts facts = new AssignmentStatusFacts(manual, ticketType);

        KieSession session = kieContainer.newKieSession();
        try {
            session.insert(facts);
            session.fireAllRules();
        } finally {
            session.dispose();
        }
        return facts;
    }

    /**
     * Returns true if a new SupportPersonnelCapacity entry should be
     * created. Mirrors the old "!exists" duplicate check exactly.
     */
    public boolean shouldCreateCapacityEntry(boolean capacityEntryExists) {
        AssignmentStatusFacts facts = AssignmentStatusFacts.forCapacityCheck(capacityEntryExists);

        KieSession session = kieContainer.newKieSession();
        try {
            session.insert(facts);
            session.fireAllRules();
        } finally {
            session.dispose();
        }
        return facts.isShouldCreateCapacityEntry();
    }
}
