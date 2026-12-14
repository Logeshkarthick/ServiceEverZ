package com.serviceeverz.userservice.workflow.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;

import com.serviceeverz.userservice.usermanagement.dto.CreateUserRequest;

/**
 * Request payload for kicking off the jBPM user-onboarding-process.
 *
 * Wraps the existing, unmodified {@link CreateUserRequest} so the
 * "Create New User Creation → Role Assignment → Account Activation"
 * orchestration can also carry the role to assign in the second step,
 * without adding a field to CreateUserRequest itself.
 */
public class UserOnboardingRequest {

    @Valid
    @NotNull
    private CreateUserRequest userDetails;

    // Role to assign to the newly created user during the
    // "Role Assignment" step. Optional — if omitted, that step is skipped.
    private Long roleId;

    public CreateUserRequest getUserDetails() {
        return userDetails;
    }

    public void setUserDetails(CreateUserRequest userDetails) {
        this.userDetails = userDetails;
    }

    public Long getRoleId() {
        return roleId;
    }

    public void setRoleId(Long roleId) {
        this.roleId = roleId;
    }
}
