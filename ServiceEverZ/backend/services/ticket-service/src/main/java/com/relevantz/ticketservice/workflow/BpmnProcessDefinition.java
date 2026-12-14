package com.relevantz.ticketservice.workflow;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

import com.relevantz.ticketservice.model.TicketStatus;

/**
 * In-memory graph model of the parsed ticket-lifecycle.bpmn2 process:
 * nodes (events/tasks, each optionally mapped to a {@link TicketStatus}) and
 * the sequence-flow edges connecting them.
 *
 * This is the object {@link BpmnProcessLoader} produces and
 * {@link TicketWorkflowEngine} interprets — deliberately just plain data,
 * no jBPM/Drools types anywhere in it.
 */
public class BpmnProcessDefinition {

    private final String processId;
    private final String processName;
    private final Map<String, WorkflowNode> nodesById = new java.util.LinkedHashMap<>();
    private final Map<TicketStatus, WorkflowNode> nodeByStatus = new EnumMap<>(TicketStatus.class);
    private final List<WorkflowTransition> transitions = new ArrayList<>();

    public BpmnProcessDefinition(String processId, String processName) {
        this.processId = processId;
        this.processName = processName;
    }

    void addNode(WorkflowNode node) {
        nodesById.put(node.getId(), node);
        if (node.getStatus() != null) {
            // First mapping wins if a status is ever mapped to more than one node.
            nodeByStatus.putIfAbsent(node.getStatus(), node);
        }
    }

    void addTransition(WorkflowTransition transition) {
        transitions.add(transition);
    }

    public String getProcessId() {
        return processId;
    }

    public String getProcessName() {
        return processName;
    }

    public WorkflowNode getNodeById(String id) {
        return nodesById.get(id);
    }

    public WorkflowNode getNodeForStatus(TicketStatus status) {
        return nodeByStatus.get(status);
    }

    public boolean hasNodeForStatus(TicketStatus status) {
        return nodeByStatus.containsKey(status);
    }

    public List<WorkflowTransition> getTransitions() {
        return Collections.unmodifiableList(transitions);
    }

    /** All outgoing edges from the node mapped to the given ticket status. */
    public List<WorkflowTransition> outgoingFrom(TicketStatus status) {
        WorkflowNode node = nodeByStatus.get(status);
        if (node == null) {
            return List.of();
        }
        List<WorkflowTransition> result = new ArrayList<>();
        for (WorkflowTransition t : transitions) {
            if (t.getSourceRef().equals(node.getId())) {
                result.add(t);
            }
        }
        return result;
    }

    /** The specific edge (if any) from one status to another. */
    public WorkflowTransition findTransition(TicketStatus from, TicketStatus to) {
        WorkflowNode source = nodeByStatus.get(from);
        WorkflowNode target = nodeByStatus.get(to);
        if (source == null || target == null) {
            return null;
        }
        for (WorkflowTransition t : transitions) {
            if (t.getSourceRef().equals(source.getId()) && t.getTargetRef().equals(target.getId())) {
                return t;
            }
        }
        return null;
    }

    public int nodeCount() {
        return nodesById.size();
    }

    public int transitionCount() {
        return transitions.size();
    }
}
