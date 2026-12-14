package com.serviceeverz.userservice.workflow.tasks;

import java.util.Map;

import org.kie.api.runtime.process.ProcessContext;
import org.springframework.stereotype.Component;

import com.serviceeverz.userservice.usermanagement.dto.CreateUserRequest;
import com.serviceeverz.userservice.usermanagement.dto.UserResponse;
import com.serviceeverz.userservice.usermanagement.service.IUserService;

/**
 * jBPM script-task handler for the "Create User" step of the
 * user-onboarding-process BPMN2 process.
 *
 * Delegates entirely to the existing, unmodified {@link IUserService#createUser}
 * method — no user-creation logic is duplicated or altered here.
 */
@Component
public class CreateUserTask {

    private final IUserService userService;

    public CreateUserTask(IUserService userService) {
        this.userService = userService;
    }

    @SuppressWarnings("unchecked")
    public void execute(ProcessContext kcontext) {
        CreateUserRequest request = (CreateUserRequest) kcontext.getVariable("createUserRequest");
        Long adminId = (Long) kcontext.getVariable("adminId");
        String adminEmail = (String) kcontext.getVariable("adminEmail");
        Map<String, Object> results = (Map<String, Object>) kcontext.getVariable("resultHolder");

        // This is the existing, unchanged createUser flow — the workflow only
        // orchestrates *when* it runs, it does not change what it does.
        UserResponse created = userService.createUser(request, adminId, adminEmail);

        kcontext.setVariable("createdUser", created);
        kcontext.setVariable("userId", created.id);
        kcontext.setVariable("userEmail", created.email);

        if (results != null) {
            results.put("createUser", "SUCCESS");
            results.put("createdUser", created);
            results.put("userId", created.id);
            results.put("userEmail", created.email);
        }
    }
}
