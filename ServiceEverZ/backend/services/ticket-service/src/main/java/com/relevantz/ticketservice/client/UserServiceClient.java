package com.relevantz.ticketservice.client;
 
import java.util.List;
import java.util.Map;
 
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
 
/**
 * Feign client that calls Team A's user-service via the API Gateway
 * to resolve email addresses for users who exist in their serviceeverz DB.
 * This is used when master-data-service doesn't have the user.
 */
@FeignClient(name = "their-user-service", url = "${their.user.service.url}")
public interface UserServiceClient {
 
    @GetMapping("/api/v1/admin/users/{userId}")
    Map<String, Object> getUserById(@PathVariable("userId") Long userId);
 
    // NEW — bulk fetch by IDs (matches InternalUserController.getUsersByIds)
    @GetMapping("/api/v1/internal/users/by-ids")
    List<Map<String, Object>> getUsersByIds(@RequestParam("ids") String ids);

    // BUG FIX (SLA countdown): fetch the SLA Management Policy that is
    // configured by the ITSM Manager in the admin dashboard (SlaManagementPage),
    // so ticket SLA deadlines are derived from that policy instead of the
    // hardcoded sla.hours.* fallback values in this service's own config.
    // Matches SlaAdminController#getPolicyByPriority in user-service.
    @GetMapping("/api/v1/admin/sla/policies/{priority}")
    Map<String, Object> getSlaPolicyByPriority(@PathVariable("priority") String priority);
}
 
 
 