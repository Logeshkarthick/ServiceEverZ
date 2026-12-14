package com.serviceeverz.userservice.workflow.tasks;

import java.util.Map;

import org.kie.api.runtime.process.ProcessContext;
import org.springframework.stereotype.Component;

import com.serviceeverz.userservice.usermanagement.service.IUserService;

/**
 * jBPM script-task handler for the "Account Activation" step of the
 * user-onboarding-process BPMN2 process.
 *
 * Delegates entirely to the existing, unmodified {@link IUserService#setActive}
 * method that is already exposed on {@code AdminUserController}.
 */
@Component
public class AccountActivationTask {

    private final IUserService userService;

    public AccountActivationTask(IUserService userService) {
        this.userService = userService;
    }

    @SuppressWarnings("unchecked")
    public void execute(ProcessContext kcontext) {
        String userEmail = (String) kcontext.getVariable("userEmail");
        Map<String, Object> results = (Map<String, Object>) kcontext.getVariable("resultHolder");

        String status;
        String message = null;
        try {
            message = userService.setActive(userEmail);
            status = "SUCCESS";
        } catch (Exception e) {
            status = "FAILED";
            message = e.getMessage();
        }

        kcontext.setVariable("activationStatus", status);

        if (results != null) {
            results.put("accountActivation", status);
            results.put("accountActivationMessage", message);
        }
    }
}
