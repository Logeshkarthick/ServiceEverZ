package com.rvz.incidentservice.client;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;

import com.rvz.incidentservice.dto.ApiResponse;
import com.rvz.incidentservice.dto.request.TriggerAssignmentRequest;
import com.rvz.incidentservice.dto.response.AssignmentResponse;

/**
 * Feign client for assignment-service. Incidents are auto-assigned by
 * calling assignment-service's existing /trigger endpoint (TimeFold-backed:
 * workload-balance + SLA-urgency constraints) instead of picking a
 * technician locally — this keeps a single source of truth for support-
 * personnel workload across tickets AND incidents, since both draw from the
 * same pool. No dependency on master-data-service for this decision.
 */
@FeignClient(name = "assignment-service", url = "${assignment.service.url}")
public interface AssignmentClient {

    @PostMapping("/trigger")
    ApiResponse<AssignmentResponse> triggerAssignment(@RequestBody TriggerAssignmentRequest request);
}
