package com.serviceeverz.userservice.workflow.controller;

import jakarta.validation.Valid;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.serviceeverz.userservice.common.dto.ApiResponse;
import com.serviceeverz.userservice.workflow.dto.UserOnboardingRequest;
import com.serviceeverz.userservice.workflow.dto.WorkflowResult;
import com.serviceeverz.userservice.workflow.service.UserOffboardingWorkflowService;
import com.serviceeverz.userservice.workflow.service.UserOnboardingWorkflowService;

/**
 * New REST endpoints that trigger the jBPM-orchestrated User
 * Onboarding/Offboarding processes. This controller is entirely additive:
 * it does not modify {@code AdminUserController} or any existing route,
 * and it sits under the already-permitted {@code /api/v1/admin/**} path
 * in {@code SecurityConfig}.
 */
@RestController
@RequestMapping("/api/v1/admin/workflow")
public class WorkflowController {

    private final UserOnboardingWorkflowService onboardingWorkflowService;
    private final UserOffboardingWorkflowService offboardingWorkflowService;

    public WorkflowController(UserOnboardingWorkflowService onboardingWorkflowService,
                               UserOffboardingWorkflowService offboardingWorkflowService) {
        this.onboardingWorkflowService = onboardingWorkflowService;
        this.offboardingWorkflowService = offboardingWorkflowService;
    }

    // Runs: New User Creation → Role Assignment → Account Activation
    @PostMapping("/users/onboard")
    public ResponseEntity<ApiResponse<WorkflowResult>> onboardUser(
            @Valid @RequestBody UserOnboardingRequest request,
            @RequestHeader(value = "X-User-Id", required = false) Long adminId,
            @RequestHeader(value = "X-User-Email", required = false) String adminEmail) {

        WorkflowResult result = onboardingWorkflowService.startOnboarding(
                request.getUserDetails(),
                request.getRoleId(),
                adminId == null ? 0L : adminId,
                adminEmail);

        return ResponseEntity.ok(result.isSuccess()
                ? ApiResponse.success("User onboarding workflow completed", result)
                : ApiResponse.error(result.getMessage(), "ONBOARDING_WORKFLOW_FAILED"));
    }

    // Runs: Deactivation → Access Revocation → Asset Reclaim (asset-service)
    @PostMapping("/users/{id}/offboard")
    public ResponseEntity<ApiResponse<WorkflowResult>> offboardUser(
            @PathVariable Long id,
            @RequestHeader(value = "X-User-Email", required = false) String adminEmail) {

        WorkflowResult result = offboardingWorkflowService.startOffboarding(id, adminEmail);

        return ResponseEntity.ok(result.isSuccess()
                ? ApiResponse.success("User offboarding workflow completed", result)
                : ApiResponse.error(result.getMessage(), "OFFBOARDING_WORKFLOW_FAILED"));
    }
}
