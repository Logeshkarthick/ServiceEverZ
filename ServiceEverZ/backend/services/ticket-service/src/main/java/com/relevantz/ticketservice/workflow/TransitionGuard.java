package com.relevantz.ticketservice.workflow;

import java.util.Map;

import com.relevantz.ticketservice.model.Ticket;

/**
 * A named guard condition attached to one or more sequence flows in
 * ticket-lifecycle.bpmn2 (via {@code <bpmn2:conditionExpression relevantz:guard="...">}).
 *
 * Guards are plain Java predicates — deliberately NOT Drools rules. The
 * service's existing Drools engine (ticket-decisions.drl) is reserved for
 * the SLA-hours / approval-routing decisions it already handles; guard
 * conditions here are simple, node-local checks on the ticket + the
 * transition's input parameters (e.g. "was a resolution note supplied?").
 */
@FunctionalInterface
public interface TransitionGuard {

    /**
     * @param ticket the ticket being transitioned (current, not-yet-mutated state)
     * @param params free-form parameters supplied by the calling service method
     *               (e.g. "resolutionNotes", "reason", "assigneeId")
     * @return {@code null}/empty if the guard passes, otherwise a human-readable
     *         reason it failed (used verbatim in the thrown {@link TicketWorkflowException})
     */
    String check(Ticket ticket, Map<String, Object> params);
}
