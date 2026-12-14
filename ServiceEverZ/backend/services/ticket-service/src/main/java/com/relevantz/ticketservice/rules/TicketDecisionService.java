package com.relevantz.ticketservice.rules;

import org.kie.api.runtime.KieContainer;
import org.kie.api.runtime.KieSession;
import org.springframework.stereotype.Service;

import com.relevantz.ticketservice.model.Priority;

/**
 * Entry point for all ticket decision-making that used to be hard-coded in
 * OurTicketServiceImpl (SLA hours by priority, "requires resource approval"
 * detection, and which approval levels apply).
 *
 * A fresh, short-lived KieSession is opened per call so this is safe to use
 * concurrently across requests without any shared mutable rule state.
 */
@Service
public class TicketDecisionService {

    private final KieContainer kieContainer;

    public TicketDecisionService(KieContainer kieContainer) {
        this.kieContainer = kieContainer;
    }

    /**
     * Runs the SLA + approval-routing rules for a ticket and returns the
     * populated fact object. Callers read slaHours(), requiresResourceApproval(),
     * and approvalLevels() off the result.
     */
    public TicketDecisionFacts evaluate(Priority priority, String itemName) {
        TicketDecisionFacts facts = new TicketDecisionFacts(priority, itemName);

        KieSession session = kieContainer.newKieSession();
        try {
            session.insert(facts);
            session.fireAllRules();
        } finally {
            session.dispose();
        }
        return facts;
    }

    /** Convenience wrapper matching the old private slaHours(Priority) signature. */
    public int slaHours(Priority priority) {
        return evaluate(priority, null).getSlaHours();
    }

    /** Convenience wrapper matching the old inline "isOthers" check. */
    public boolean requiresResourceApproval(String itemName) {
        return evaluate(null, itemName).isRequiresResourceApproval();
    }
}
