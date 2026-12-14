package com.serviceeverz.userservice.workflow.dto;

import java.util.Map;

/**
 * Summary of a single jBPM process-instance run (onboarding or
 * offboarding), returned to the caller of the workflow REST endpoints.
 */
public class WorkflowResult {

    private boolean success;
    private String message;
    private Long processInstanceId;
    private String processStatus;
    private Map<String, Object> steps;

    public static WorkflowResult ok(Long processInstanceId, String processStatus, Map<String, Object> steps) {
        WorkflowResult r = new WorkflowResult();
        r.success = true;
        r.message = "Workflow completed";
        r.processInstanceId = processInstanceId;
        r.processStatus = processStatus;
        r.steps = steps;
        return r;
    }

    public static WorkflowResult failed(String message, Map<String, Object> steps) {
        WorkflowResult r = new WorkflowResult();
        r.success = false;
        r.message = message;
        r.steps = steps;
        return r;
    }

    public boolean isSuccess() {
        return success;
    }

    public String getMessage() {
        return message;
    }

    public Long getProcessInstanceId() {
        return processInstanceId;
    }

    public String getProcessStatus() {
        return processStatus;
    }

    public Map<String, Object> getSteps() {
        return steps;
    }
}
