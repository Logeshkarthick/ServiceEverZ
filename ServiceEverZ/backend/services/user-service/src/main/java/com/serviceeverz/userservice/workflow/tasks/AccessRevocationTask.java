package com.serviceeverz.userservice.workflow.tasks;

import java.util.Map;

import org.kie.api.runtime.process.ProcessContext;
import org.springframework.stereotype.Component;

import com.serviceeverz.userservice.client.RoleServiceClient;

/**
 * jBPM script-task handler for the "Access Revocation" step of the
 * user-offboarding-process BPMN2 process. Calls the existing (unchanged)
 * {@link RoleServiceClient} to strip every role held by the user that was
 * just deactivated by {@link DeactivationTask}.
 *
 * Failures are recorded rather than thrown so that the remaining
 * "Asset Reclaim" step still runs and the caller gets full visibility
 * into which cross-service steps of the offboarding succeeded.
 */
@Component
public class AccessRevocationTask {

    private final RoleServiceClient roleServiceClient;

    public AccessRevocationTask(RoleServiceClient roleServiceClient) {
        this.roleServiceClient = roleServiceClient;
    }

    @SuppressWarnings("unchecked")
    public void execute(ProcessContext kcontext) {
        Long userId = (Long) kcontext.getVariable("userId");
        Map<String, Object> results = (Map<String, Object>) kcontext.getVariable("resultHolder");

        String status;
        String message = null;
        try {
            roleServiceClient.revokeAllRolesForUser(userId);
            status = "SUCCESS";
        } catch (Exception e) {
            status = "FAILED";
            message = e.getMessage();
        }

        kcontext.setVariable("accessRevocationStatus", status);

        if (results != null) {
            results.put("accessRevocation", status);
            if (message != null) {
                results.put("accessRevocationMessage", message);
            }
        }
    }
}
