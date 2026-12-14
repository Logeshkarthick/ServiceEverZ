package com.serviceeverz.userservice.workflow.tasks;

import java.util.Map;

import org.kie.api.runtime.process.ProcessContext;
import org.springframework.stereotype.Component;

import com.serviceeverz.userservice.client.RoleServiceClient;
import com.serviceeverz.userservice.client.dto.AssignRoleRequest;

/**
 * jBPM script-task handler for the "Role Assignment" step of the
 * user-onboarding-process BPMN2 process. Calls the existing (unchanged)
 * {@link RoleServiceClient} to assign the requested role to the user that
 * was just created by {@link CreateUserTask}.
 *
 * A role-service outage does not roll back the already-created user
 * account (there is nothing to compensate — the account row is already
 * committed), so failures here are recorded in the result map rather than
 * aborting the rest of the onboarding process, mirroring the defensive
 * try/catch style already used elsewhere in this codebase
 * (e.g. {@code UserServiceImpl.getEligibleManagers}).
 */
@Component
public class RoleAssignmentTask {

    private final RoleServiceClient roleServiceClient;

    public RoleAssignmentTask(RoleServiceClient roleServiceClient) {
        this.roleServiceClient = roleServiceClient;
    }

    @SuppressWarnings("unchecked")
    public void execute(ProcessContext kcontext) {
        Long userId = (Long) kcontext.getVariable("userId");
        Long roleId = (Long) kcontext.getVariable("roleId");
        Map<String, Object> results = (Map<String, Object>) kcontext.getVariable("resultHolder");

        String status;
        String message = null;
        if (roleId == null) {
            status = "SKIPPED";
            message = "No roleId supplied — skipping role assignment";
        } else {
            try {
                roleServiceClient.assignRoleToUser(new AssignRoleRequest(userId, roleId));
                status = "SUCCESS";
            } catch (Exception e) {
                status = "FAILED";
                message = e.getMessage();
            }
        }

        kcontext.setVariable("roleAssignmentStatus", status);

        if (results != null) {
            results.put("roleAssignment", status);
            if (message != null) {
                results.put("roleAssignmentMessage", message);
            }
        }
    }
}
