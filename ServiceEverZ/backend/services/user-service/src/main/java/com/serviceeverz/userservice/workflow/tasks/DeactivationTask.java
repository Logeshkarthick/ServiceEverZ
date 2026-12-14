package com.serviceeverz.userservice.workflow.tasks;

import java.util.Map;

import org.kie.api.runtime.process.ProcessContext;
import org.springframework.stereotype.Component;

import com.serviceeverz.userservice.usermanagement.service.IUserService;

/**
 * jBPM script-task handler for the "Deactivation" step of the
 * user-offboarding-process BPMN2 process.
 *
 * Delegates entirely to the existing, unmodified {@link IUserService#disableUser}
 * method. This step is treated as critical: if it fails, the exception
 * propagates and the offboarding process instance aborts, since access
 * revocation / asset reclaim should not proceed against a user that
 * failed to deactivate.
 */
@Component
public class DeactivationTask {

    private final IUserService userService;

    public DeactivationTask(IUserService userService) {
        this.userService = userService;
    }

    @SuppressWarnings("unchecked")
    public void execute(ProcessContext kcontext) {
        Long userId = (Long) kcontext.getVariable("userId");
        String adminEmail = (String) kcontext.getVariable("adminEmail");
        Map<String, Object> results = (Map<String, Object>) kcontext.getVariable("resultHolder");

        // Existing, unchanged deactivation flow.
        userService.disableUser(userId, adminEmail);

        kcontext.setVariable("deactivationStatus", "SUCCESS");

        if (results != null) {
            results.put("deactivation", "SUCCESS");
        }
    }
}
