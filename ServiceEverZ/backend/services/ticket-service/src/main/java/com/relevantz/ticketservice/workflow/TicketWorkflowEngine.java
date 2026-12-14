package com.relevantz.ticketservice.workflow;

import java.io.InputStream;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

import jakarta.annotation.PostConstruct;

import com.relevantz.ticketservice.model.Ticket;
import com.relevantz.ticketservice.model.TicketStatus;

/**
 * Interprets the ticket-lifecycle.bpmn2 process graph to replace the
 * scattered enum/if-else status-transition checks that used to live across
 * {@code TicketService} and {@code OurTicketServiceImpl}.
 *
 * Each status change a caller wants to make is validated as a single call:
 * <pre>
 *   workflowEngine.transition(ticket, TicketStatus.RESOLVED,
 *       Map.of("resolutionNotes", resolutionMessage));
 * </pre>
 * — which (a) confirms a sequence flow for that exact move exists in the
 * BPMN2 diagram, and (b) evaluates that flow's guard condition, if any.
 * On success the caller is free to actually set {@code ticket.setStatus(...)}
 * and save — this engine never mutates the ticket itself, keeping every
 * existing side-effect (SLA math, emails, CSAT triggers, history rows, RMO/
 * approval-service calls) exactly where it already lives.
 *
 * The graph is loaded once at startup from the classpath and interpreted
 * with a small, dependency-free reader (see {@link BpmnProcessLoader}) —
 * no jBPM engine, and the existing Drools rules engine (DroolsConfig /
 * ticket-decisions.drl / TicketDecisionService) is completely untouched.
 */
@Component
public class TicketWorkflowEngine {

    private static final Logger log = LoggerFactory.getLogger(TicketWorkflowEngine.class);
    private static final String BPMN_CLASSPATH_LOCATION = "workflow/ticket-lifecycle.bpmn2";

    private volatile BpmnProcessDefinition definition;
    private final Map<String, TransitionGuard> guards = new HashMap<>();

    public TicketWorkflowEngine() {
        registerGuards();
    }

    @PostConstruct
    void loadProcessDefinition() {
        try (InputStream in = new ClassPathResource(BPMN_CLASSPATH_LOCATION).getInputStream()) {
            this.definition = BpmnProcessLoader.load(in);
            log.info("Loaded ticket lifecycle BPMN2 process '{}' — {} nodes, {} transitions",
                    definition.getProcessId(), definition.nodeCount(), definition.transitionCount());
        } catch (Exception e) {
            throw new IllegalStateException(
                    "Could not load " + BPMN_CLASSPATH_LOCATION + " — ticket status transitions cannot be validated",
                    e);
        }
    }

    // =========================================================
    // Guard registry
    // =========================================================

    private void registerGuards() {
        guards.put("requireAssignee", (ticket, params) -> {
            Object assigneeId = params.get("assigneeId");
            Long existing = ticket.getAssigneeId();
            if (assigneeId == null && existing == null) {
                return "An assignee is required to assign this ticket";
            }
            return null;
        });

        guards.put("requireResolutionNotes", (ticket, params) -> {
            String notes = stringParam(params, "resolutionNotes");
            if (isBlank(notes) && isBlank(ticket.getResolutionNotes())) {
                return "A resolution note is required before a ticket can be moved to Resolved";
            }
            return null;
        });

        guards.put("requireHoldReason", (ticket, params) -> {
            String reason = stringParam(params, "reason");
            if (isBlank(reason)) {
                return "A hold reason is required to pause this ticket's SLA";
            }
            return null;
        });

        guards.put("requireCancelReason", (ticket, params) -> {
            String reason = stringParam(params, "reason");
            if (isBlank(reason)) {
                return "A cancellation reason is required";
            }
            return null;
        });

        guards.put("requireReopenReason", (ticket, params) -> {
            String reason = stringParam(params, "reason");
            if (isBlank(reason)) {
                return "A reason is required to reopen this ticket";
            }
            return null;
        });
    }

    // =========================================================
    // Public API
    // =========================================================

    public BpmnProcessDefinition getDefinition() {
        return definition;
    }

    /**
     * Validates that {@code to} is a legal next status for {@code ticket}
     * given its current status, per the BPMN2 process graph, and runs the
     * matched flow's guard condition (if any). Throws
     * {@link TicketWorkflowException} on any failure. Never mutates the
     * ticket — callers still perform {@code ticket.setStatus(to)} themselves
     * once this returns successfully.
     *
     * @return the matched {@link WorkflowTransition}, useful for audit/history messages
     */
    public WorkflowTransition transition(Ticket ticket, TicketStatus to, Map<String, Object> params) {
        TicketStatus from = ticket.getStatus();
        Map<String, Object> safeParams = params != null ? params : Map.of();

        if (from == to) {
            throw new TicketWorkflowException("Ticket is already in status " + to);
        }

        if (!definition.hasNodeForStatus(from)) {
            throw new TicketWorkflowException(
                    "Current status " + from + " is not part of the ticket lifecycle process");
        }
        if (!definition.hasNodeForStatus(to)) {
            throw new TicketWorkflowException(
                    "Target status " + to + " is not part of the ticket lifecycle process");
        }

        WorkflowNode fromNode = definition.getNodeForStatus(from);
        if (fromNode.isTerminal()) {
            throw new TicketWorkflowException(
                    "Ticket is in a terminal status (" + from + ") and cannot be updated further");
        }

        WorkflowTransition match = definition.findTransition(from, to);
        if (match == null) {
            throw new TicketWorkflowException(
                    "Illegal ticket status transition: " + from + " -> " + to
                            + " (no matching flow in the ticket lifecycle process diagram)");
        }

        applyGuard(match, ticket, safeParams);

        log.debug("Ticket {} workflow transition validated: {}", ticket.getTicketId(), match);
        return match;
    }

    /** Convenience overload for callers with no extra parameters. */
    public WorkflowTransition transition(Ticket ticket, TicketStatus to) {
        return transition(ticket, to, Map.of());
    }

    /**
     * Validates a status edge purely against the process graph (source ->
     * target status), independent of any particular ticket instance or its
     * currently-persisted status. Used for composite, multi-hop moves like
     * "assign" where the intermediate ASSIGNED status is recorded in
     * history but is never actually the value persisted on
     * {@code ticket.status} (the service jumps straight through to
     * IN_PROGRESS, matching the existing, intentional behaviour).
     */
    public WorkflowTransition assertEdge(TicketStatus from, TicketStatus to, Ticket ticket, Map<String, Object> params) {
        WorkflowTransition match = definition.findTransition(from, to);
        if (match == null) {
            throw new TicketWorkflowException(
                    "Illegal ticket status transition: " + from + " -> " + to
                            + " (no matching flow in the ticket lifecycle process diagram)");
        }
        applyGuard(match, ticket, params != null ? params : Map.of());
        return match;
    }

    /** All statuses the given status may legally move to next, per the diagram. */
    public List<WorkflowTransition> availableTransitions(TicketStatus from) {
        return definition.outgoingFrom(from);
    }

    private void applyGuard(WorkflowTransition transition, Ticket ticket, Map<String, Object> params) {
        if (transition.getGuardName() == null) {
            return;
        }
        TransitionGuard guard = guards.get(transition.getGuardName());
        if (guard == null) {
            log.warn("BPMN flow {} references unknown guard '{}' — skipping (treated as pass)",
                    transition.getId(), transition.getGuardName());
            return;
        }
        String failure = guard.check(ticket, params);
        if (failure != null && !failure.isBlank()) {
            throw new TicketWorkflowException(failure);
        }
    }

    private static String stringParam(Map<String, Object> params, String key) {
        Object v = params.get(key);
        return v != null ? v.toString() : null;
    }

    private static boolean isBlank(String s) {
        return s == null || s.isBlank();
    }
}
