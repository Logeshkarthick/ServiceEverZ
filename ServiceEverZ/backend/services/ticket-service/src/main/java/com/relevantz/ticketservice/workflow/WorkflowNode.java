package com.relevantz.ticketservice.workflow;

import com.relevantz.ticketservice.model.TicketStatus;

/**
 * A single node (event or task) parsed out of the ticket-lifecycle.bpmn2
 * process definition.
 *
 * {@code status} is the {@link TicketStatus} this BPMN node represents
 * (read from the {@code relevantz:status} extension attribute on the
 * element). Start/end "marker" nodes that don't correspond to a persisted
 * ticket status (like the initial start event) have a {@code null} status.
 */
public class WorkflowNode {

    private final String id;
    private final String name;
    private final String bpmnType; // startEvent | endEvent | userTask
    private final TicketStatus status;

    public WorkflowNode(String id, String name, String bpmnType, TicketStatus status) {
        this.id = id;
        this.name = name;
        this.bpmnType = bpmnType;
        this.status = status;
    }

    public String getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public String getBpmnType() {
        return bpmnType;
    }

    public TicketStatus getStatus() {
        return status;
    }

    public boolean isTerminal() {
        return "endEvent".equals(bpmnType);
    }

    @Override
    public String toString() {
        return id + "(" + status + ")";
    }
}
