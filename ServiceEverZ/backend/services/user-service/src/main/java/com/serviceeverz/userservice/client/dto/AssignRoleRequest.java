package com.serviceeverz.userservice.client.dto;

// ── NEW (jBPM onboarding workflow): payload for role-service's
//    "assign role to user" internal endpoint, invoked from the
//    User Onboarding process's "Role Assignment" task. ──────────────────────
public class AssignRoleRequest {

    private Long userId;
    private Long roleId;

    public AssignRoleRequest() {
    }

    public AssignRoleRequest(Long userId, Long roleId) {
        this.userId = userId;
        this.roleId = roleId;
    }

    public Long getUserId() {
        return userId;
    }

    public void setUserId(Long userId) {
        this.userId = userId;
    }

    public Long getRoleId() {
        return roleId;
    }

    public void setRoleId(Long roleId) {
        this.roleId = roleId;
    }
}
