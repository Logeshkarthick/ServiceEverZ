package com.relevantz.ticketservice.workflow;

/**
 * A single {@code <bpmn2:sequenceFlow>} edge parsed out of the
 * ticket-lifecycle.bpmn2 process definition — i.e. one legal move from one
 * {@link WorkflowNode} to another.
 *
 * {@code guardName} is the name carried in the flow's
 * {@code <bpmn2:conditionExpression relevantz:guard="...">} (nullable — not
 * every transition needs a guard). It is looked up in
 * {@link TicketWorkflowEngine}'s guard registry at evaluation time.
 */
public class WorkflowTransition {

    private final String id;
    private final String name;
    private final String sourceRef;
    private final String targetRef;
    private final String guardName;

    public WorkflowTransition(String id, String name, String sourceRef, String targetRef, String guardName) {
        this.id = id;
        this.name = name;
        this.sourceRef = sourceRef;
        this.targetRef = targetRef;
        this.guardName = guardName;
    }

    public String getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public String getSourceRef() {
        return sourceRef;
    }

    public String getTargetRef() {
        return targetRef;
    }

    public String getGuardName() {
        return guardName;
    }

    @Override
    public String toString() {
        return sourceRef + " --[" + (name != null ? name : id) + "]--> " + targetRef;
    }
}
