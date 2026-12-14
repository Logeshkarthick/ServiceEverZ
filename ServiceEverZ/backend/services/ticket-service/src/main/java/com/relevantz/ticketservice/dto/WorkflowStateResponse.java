package com.relevantz.ticketservice.dto;

import java.util.List;

import com.relevantz.ticketservice.model.TicketStatus;

/**
 * Read-only view of where a ticket currently sits in the ticket-lifecycle.bpmn2
 * process graph, and which moves are legal from here — lets the frontend
 * render the same visual, auditable flow the backend now enforces (e.g. only
 * showing a "Resolve" button when a Resolve flow actually exists from the
 * ticket's current node).
 */
public class WorkflowStateResponse {

    private String processId;
    private String processName;
    private TicketStatus currentStatus;
    private String currentNodeName;
    private boolean terminal;
    private List<AvailableMove> availableMoves;

    public static class AvailableMove {
        private String flowId;
        private String flowName;
        private TicketStatus targetStatus;
        private String targetNodeName;
        private boolean guarded;

        public AvailableMove() {
        }

        public AvailableMove(String flowId, String flowName, TicketStatus targetStatus, String targetNodeName, boolean guarded) {
            this.flowId = flowId;
            this.flowName = flowName;
            this.targetStatus = targetStatus;
            this.targetNodeName = targetNodeName;
            this.guarded = guarded;
        }

        public String getFlowId() { return flowId; }
        public void setFlowId(String flowId) { this.flowId = flowId; }

        public String getFlowName() { return flowName; }
        public void setFlowName(String flowName) { this.flowName = flowName; }

        public TicketStatus getTargetStatus() { return targetStatus; }
        public void setTargetStatus(TicketStatus targetStatus) { this.targetStatus = targetStatus; }

        public String getTargetNodeName() { return targetNodeName; }
        public void setTargetNodeName(String targetNodeName) { this.targetNodeName = targetNodeName; }

        public boolean isGuarded() { return guarded; }
        public void setGuarded(boolean guarded) { this.guarded = guarded; }
    }

    public String getProcessId() { return processId; }
    public void setProcessId(String processId) { this.processId = processId; }

    public String getProcessName() { return processName; }
    public void setProcessName(String processName) { this.processName = processName; }

    public TicketStatus getCurrentStatus() { return currentStatus; }
    public void setCurrentStatus(TicketStatus currentStatus) { this.currentStatus = currentStatus; }

    public String getCurrentNodeName() { return currentNodeName; }
    public void setCurrentNodeName(String currentNodeName) { this.currentNodeName = currentNodeName; }

    public boolean isTerminal() { return terminal; }
    public void setTerminal(boolean terminal) { this.terminal = terminal; }

    public List<AvailableMove> getAvailableMoves() { return availableMoves; }
    public void setAvailableMoves(List<AvailableMove> availableMoves) { this.availableMoves = availableMoves; }
}
