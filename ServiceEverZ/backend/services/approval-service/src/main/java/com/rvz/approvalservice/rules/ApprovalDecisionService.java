package com.rvz.approvalservice.rules;

import org.kie.api.runtime.KieContainer;
import org.kie.api.runtime.KieSession;
import org.springframework.stereotype.Service;

import com.rvz.approvalservice.entity.TicketStatus;

/**
 * Entry point for approval decision-making previously hardcoded in
 * ApprovalServiceImpl: SLA minutes by priority, the history-status
 * lookup written on each approval action, and the pre-condition guard
 * checks before each approval level is allowed to act.
 *
 * A fresh, short-lived KieSession is opened per call so this is safe to
 * use concurrently across requests.
 */
@Service
public class ApprovalDecisionService {

    private final KieContainer kieContainer;

    public ApprovalDecisionService(KieContainer kieContainer) {
        this.kieContainer = kieContainer;
    }

    /**
     * Returns the SLA minutes for the given ticket priority. Defaults to
     * 1440 (the old switch's default arm) when no rule matches.
     */
    public long slaMinutes(String priority) {
        SlaMinutesFacts facts = new SlaMinutesFacts(priority);
        run(facts);
        return facts.getSlaMinutes();
    }

    /**
     * Returns the TicketStatus to write to history for the given level
     * and outcome. Mirrors the old level/outcome switch exactly.
     */
    public TicketStatus historyStatus(String level, boolean rejected) {
        HistoryStatusFacts facts = new HistoryStatusFacts(level, rejected);
        run(facts);
        return facts.getHistoryStatus();
    }

    /**
     * Evaluates whether an approval action at the given level is allowed
     * to proceed right now. Mirrors the pre-condition guard checks at the
     * top of processL1/processL2/processResourceOwner exactly — same
     * conditions, same denial-reason text as the original exceptions.
     */
    public ApprovalGuardFacts evaluateGuard(String level, boolean requiresResourceApproval,
                                             String l1Status, String l2Status, String resourceOwnerStatus) {
        ApprovalGuardFacts facts = new ApprovalGuardFacts(level, requiresResourceApproval,
                l1Status, l2Status, resourceOwnerStatus);
        run(facts);
        return facts;
    }

    private void run(Object facts) {
        KieSession session = kieContainer.newKieSession();
        try {
            session.insert(facts);
            session.fireAllRules();
        } finally {
            session.dispose();
        }
    }
}
