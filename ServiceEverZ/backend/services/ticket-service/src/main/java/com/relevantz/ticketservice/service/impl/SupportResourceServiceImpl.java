package com.relevantz.ticketservice.service.impl;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.relevantz.ticketservice.client.RoleServiceClient;
import com.relevantz.ticketservice.client.UserServiceClient;
import com.relevantz.ticketservice.dto.SupportResourceDtos.CreateSupportResourceRequest;
import com.relevantz.ticketservice.dto.SupportResourceDtos.SupportResourceResponse;
import com.relevantz.ticketservice.dto.SupportResourceDtos.UpdateStatusRequest;
import com.relevantz.ticketservice.exception.ResourceNotFoundException;
import com.relevantz.ticketservice.model.ResourceStatus;
import com.relevantz.ticketservice.model.SupportResource;
import com.relevantz.ticketservice.repository.SupportResourceRepository;
import com.relevantz.ticketservice.service.SupportResourceService;

@Service
public class SupportResourceServiceImpl implements SupportResourceService {

    private final SupportResourceRepository supportResourceRepository;
    private final RoleServiceClient roleServiceClient;
    private final UserServiceClient userServiceClient;

    public SupportResourceServiceImpl(
            SupportResourceRepository supportResourceRepository,
            RoleServiceClient roleServiceClient,
            UserServiceClient userServiceClient) {
        this.supportResourceRepository = supportResourceRepository;
        this.roleServiceClient = roleServiceClient;
        this.userServiceClient = userServiceClient;
    }

    @Override
    @Transactional(readOnly = true)
    public List<SupportResourceResponse> getAllResources() {
        return supportResourceRepository.findAllByOrderByResourceNameAsc()
                .stream()
                .map(this::toResponse)
                .collect(Collectors.toList());
    }

    /**
     * Syncs SUPPORT_PERSONNEL from role-service + user-service into our table,
     * then returns the full list.  Any new user gets auto-registered as AVAILABLE.
     * Users already in the DB keep their existing status unchanged.
     */
    @Override
    @Transactional
    public List<SupportResourceResponse> getAllResourcesSynced() {
        try {
            // 1. Get all userIds with SUPPORT_PERSONNEL role
            List<Long> userIds = roleServiceClient.getUserIdsByRoleName("SUPPORT_PERSONNEL");
            if (userIds == null || userIds.isEmpty()) {
                return getAllResources();
            }

            // 2. Fetch their names/emails from user-service (same pattern as CollaborationService)
            String ids = userIds.stream().map(String::valueOf).collect(Collectors.joining(","));
            List<Map<String, Object>> users = userServiceClient.getUsersByIds(ids);

            // 3. For each user, auto-register in support_resource if not already there
            for (Map<String, Object> u : users) {
                if (u == null) continue;

                Long userId = u.get("id") != null
                        ? Long.valueOf(u.get("id").toString()) : null;
                if (userId == null) continue;

                // Already tracked → skip (preserve existing status)
                if (supportResourceRepository.findByUserId(userId).isPresent()) continue;

                String fullName = (String) u.getOrDefault("fullName", "");
                if (fullName == null || fullName.isBlank()) {
                    String first = u.getOrDefault("firstName", "").toString();
                    String last  = u.getOrDefault("lastName",  "").toString();
                    fullName = (first + " " + last).trim();
                }
                if (fullName.isBlank()) {
                    fullName = u.getOrDefault("email", "User-" + userId).toString();
                }

                // Generate a stable employee ID from userId (e.g. EMP1001)
                String employeeId = "EMP" + (1000 + userId);

                // Use department/team if user-service provides it, else default
                String team = u.containsKey("department")
                        ? u.get("department").toString()
                        : "Support";

                SupportResource resource = new SupportResource();
                resource.setUserId(userId);
                resource.setResourceName(fullName);
                resource.setEmployeeId(employeeId);
                resource.setTeam(team);
                resource.setStatus(ResourceStatus.AVAILABLE);
                supportResourceRepository.save(resource);
            }
        } catch (Exception e) {
            // If role-service or user-service is down, fall back to DB data
            System.err.println("[SupportResourceService] Sync failed, returning DB data: " + e.getMessage());
        }

        return getAllResources();
    }

    @Override
    @Transactional(readOnly = true)
    public List<SupportResourceResponse> getResourcesByStatus(ResourceStatus status) {
        return supportResourceRepository.findByStatus(status)
                .stream()
                .map(this::toResponse)
                .collect(Collectors.toList());
    }

    @Override
    @Transactional
    public SupportResourceResponse createResource(CreateSupportResourceRequest request) {
        SupportResource resource = new SupportResource();
        resource.setUserId(request.getUserId());
        resource.setResourceName(request.getResourceName());
        resource.setEmployeeId(request.getEmployeeId());
        resource.setTeam(request.getTeam());
        resource.setStatus(ResourceStatus.AVAILABLE);
        return toResponse(supportResourceRepository.save(resource));
    }

    @Override
    @Transactional
    public SupportResourceResponse updateStatus(Long resourceId, UpdateStatusRequest request) {
        SupportResource resource = supportResourceRepository.findById(resourceId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Support resource not found with id: " + resourceId));

        if (request.getStatus() == null) {
            throw new IllegalArgumentException("status is required (AVAILABLE or ON_LEAVE)");
        }

        resource.setStatus(request.getStatus());
        resource.setUpdatedBy(request.getUpdatedBy());
        resource.setUpdatedByName(request.getUpdatedByName());
        return toResponse(supportResourceRepository.save(resource));
    }

    @Override
    @Transactional(readOnly = true)
    public List<Long> getUserIdsOnLeave() {
        return supportResourceRepository.findUserIdsOnLeave();
    }

    @Override
    @Transactional(readOnly = true)
    public boolean isUserAvailable(Long userId) {
        if (userId == null) return true;
        return supportResourceRepository.findByUserId(userId)
                .map(r -> r.getStatus() == ResourceStatus.AVAILABLE)
                .orElse(true); // not tracked = treat as available
    }

    private SupportResourceResponse toResponse(SupportResource r) {
        SupportResourceResponse dto = new SupportResourceResponse();
        dto.setResourceId(r.getResourceId());
        dto.setUserId(r.getUserId());
        dto.setResourceName(r.getResourceName());
        dto.setEmployeeId(r.getEmployeeId());
        dto.setTeam(r.getTeam());
        dto.setStatus(r.getStatus());
        dto.setUpdatedBy(r.getUpdatedBy());
        dto.setUpdatedByName(r.getUpdatedByName());
        dto.setCreatedAt(r.getCreatedAt());
        dto.setUpdatedAt(r.getUpdatedAt());
        return dto;
    }
}
