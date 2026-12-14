package com.rvz.assignmentservice.client;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;

import java.util.Map;

/**
 * Feign client for Support Resource Availability endpoints in ticket-service.
 * Base URL = http://api-gateway:8080/api/support-resources
 *
 * Used by:
 *  - Issue 1: triggerAssignment() filters out On Leave resources from auto-assignment
 *  - Issue 2: getAllCapacity() enriches personnel list with actual availability status
 */
@FeignClient(name = "support-resource-client", url = "${support.resource.url}")
public interface SupportResourceClient {

    /**
     * Returns ApiResponse<List<Long>> — list of userIds currently On Leave.
     * GET /api/support-resources/on-leave/user-ids
     */
    @GetMapping("/on-leave/user-ids")
    Map<String, Object> getUserIdsOnLeave();

    /**
     * Returns ApiResponse<List<SupportResourceResponse>> — all resources with status.
     * GET /api/support-resources
     */
    @GetMapping
    Map<String, Object> getAllSupportResources();
}
