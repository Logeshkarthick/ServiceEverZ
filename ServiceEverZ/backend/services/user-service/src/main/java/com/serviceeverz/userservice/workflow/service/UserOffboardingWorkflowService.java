package com.serviceeverz.userservice.workflow.service;

import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.kie.api.runtime.KieSession;
import org.kie.api.runtime.process.ProcessInstance;
import org.springframework.stereotype.Service;

import com.serviceeverz.userservice.workflow.dto.WorkflowResult;

/**
 * Starts and drives the "user-offboarding-process" jBPM process, which
 * models: Deactivation → Access Revocation → Asset Reclaim (linking to
 * asset-service) as a cross-service orchestrated process.
 *
 * The three steps are executed by the existing, unmodified
 * {@code IUserService} and {@code RoleServiceClient}, plus the new
 * {@code AssetServiceClient}, through the jBPM script tasks in
 * {@code workflow.tasks} — this service is only responsible for starting
 * the process and collecting its outcome.
 */
@Service
public class UserOffboardingWorkflowService {

    private static final String PROCESS_ID = "user-offboarding-process";

    private final org.kie.api.runtime.KieContainer workflowKieContainer;

    public UserOffboardingWorkflowService(org.kie.api.runtime.KieContainer workflowKieContainer) {
        this.workflowKieContainer = workflowKieContainer;
    }

    public WorkflowResult startOffboarding(Long userId, String adminEmail) {

        Map<String, Object> resultHolder = new ConcurrentHashMap<>();

        Map<String, Object> params = new HashMap<>();
        params.put("userId", userId);
        params.put("adminEmail", adminEmail);
        params.put("resultHolder", resultHolder);

        try {
            KieSession kieSession = workflowKieContainer.newKieSession();
            try {
                ProcessInstance instance = kieSession.startProcess(PROCESS_ID, params);
                String status = processStateLabel(instance.getState());
                return WorkflowResult.ok(instance.getId(), status, resultHolder);
            } finally {
                kieSession.dispose();
            }
        } catch (Exception e) {
            resultHolder.putIfAbsent("deactivation", "FAILED");
            return WorkflowResult.failed(
                    "User offboarding workflow failed: " + rootMessage(e), resultHolder);
        }
    }

    private String processStateLabel(int state) {
        switch (state) {
            case ProcessInstance.STATE_COMPLETED:
                return "COMPLETED";
            case ProcessInstance.STATE_ABORTED:
                return "ABORTED";
            case ProcessInstance.STATE_ACTIVE:
                return "ACTIVE";
            default:
                return "UNKNOWN";
        }
    }

    private String rootMessage(Throwable t) {
        Throwable cause = t;
        while (cause.getCause() != null) {
            cause = cause.getCause();
        }
        return cause.getMessage() != null ? cause.getMessage() : cause.toString();
    }
}
