package com.serviceeverz.userservice.client;
 
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
 
import java.util.List;

import com.serviceeverz.userservice.client.dto.AssignRoleRequest;
 
@FeignClient(name = "role-service")
public interface RoleServiceClient {
 
    // ── EXISTING ──────────────────────────────────────────────────────────────
    @GetMapping("/api/v1/internal/roles/user/{userId}")
    List<String> getRolesForUser(@PathVariable("userId") Long userId);
 
    @GetMapping("/api/v1/internal/roles/{roleId}/user-ids")
    List<Long> getUserIdsByRole(@PathVariable("roleId") Long roleId);
 
    @GetMapping("/api/v1/internal/roles/assigned-user-ids")
    List<Long> getAllAssignedUserIds();
 
    // ── NEW: get userIds by role NAME (not ID) ────────────────────────────────
    @GetMapping("/api/v1/internal/roles/by-name/{roleName}/user-ids")
    List<Long> getUserIdsByRoleName(@PathVariable("roleName") String roleName);

    // ── NEW (jBPM onboarding/offboarding orchestration) ────────────────────────
    // Assigns a role to a user as part of the onboarding workflow's
    // "Role Assignment" step.
    @PostMapping("/api/v1/internal/roles/assign")
    void assignRoleToUser(@RequestBody AssignRoleRequest request);

    // Revokes every role held by a user as part of the offboarding workflow's
    // "Access Revocation" step.
    @PostMapping("/api/v1/internal/roles/revoke-all/{userId}")
    void revokeAllRolesForUser(@PathVariable("userId") Long userId);
}
 