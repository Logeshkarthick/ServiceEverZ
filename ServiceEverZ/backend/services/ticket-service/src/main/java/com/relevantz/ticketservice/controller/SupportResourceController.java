package com.relevantz.ticketservice.controller;

import java.time.LocalDateTime;
import java.util.List;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.relevantz.ticketservice.dto.ApiResponse;
import com.relevantz.ticketservice.dto.SupportResourceDtos.CreateSupportResourceRequest;
import com.relevantz.ticketservice.dto.SupportResourceDtos.SupportResourceResponse;
import com.relevantz.ticketservice.dto.SupportResourceDtos.UpdateStatusRequest;
import com.relevantz.ticketservice.model.ResourceStatus;
import com.relevantz.ticketservice.service.SupportResourceService;

/**
 * Support Resource Availability Management.
 *
 * Lets an ITSM Manager view all support resources and toggle their
 * availability (Available / On Leave). Resources marked On Leave are
 * excluded from ticket auto-assignment.
 */
@RestController
@RequestMapping("/api/support-resources")
public class SupportResourceController {

    private final SupportResourceService supportResourceService;

    public SupportResourceController(SupportResourceService supportResourceService) {
        this.supportResourceService = supportResourceService;
    }

    /** AC-1: ITSM Manager can view all support resources.
     *  Uses synced fetch — auto-registers SUPPORT_PERSONNEL from user-service
     *  so the table is never empty even on first load. */
    @GetMapping
    public ResponseEntity<ApiResponse<List<SupportResourceResponse>>> getAllResources(
            @RequestParam(required = false) ResourceStatus status) {

        List<SupportResourceResponse> resources = (status != null)
                ? supportResourceService.getResourcesByStatus(status)
                : supportResourceService.getAllResourcesSynced();

        return ResponseEntity.ok(success("Support resources fetched successfully", resources));
    }

    @PostMapping
    public ResponseEntity<ApiResponse<SupportResourceResponse>> createResource(
            @RequestBody CreateSupportResourceRequest request) {

        SupportResourceResponse created = supportResourceService.createResource(request);
        return ResponseEntity.ok(success("Support resource created successfully", created));
    }

    /** AC-2 & AC-5: ITSM Manager updates status; change is saved and reflected immediately. */
    @PutMapping("/{resourceId}/status")
    public ResponseEntity<ApiResponse<SupportResourceResponse>> updateStatus(
            @PathVariable Long resourceId,
            @RequestBody UpdateStatusRequest request) {

        SupportResourceResponse updated = supportResourceService.updateStatus(resourceId, request);
        String message = updated.getStatus() == ResourceStatus.ON_LEAVE
                ? "Resource marked as On Leave"
                : "Resource marked as Available";

        return ResponseEntity.ok(success(message, updated));
    }

    /** Convenience shortcuts used by the frontend action buttons. */
    @PutMapping("/{resourceId}/mark-on-leave")
    public ResponseEntity<ApiResponse<SupportResourceResponse>> markOnLeave(
            @PathVariable Long resourceId,
            @RequestParam(required = false) Long updatedBy,
            @RequestParam(required = false) String updatedByName) {

        UpdateStatusRequest req = new UpdateStatusRequest();
        req.setStatus(ResourceStatus.ON_LEAVE);
        req.setUpdatedBy(updatedBy);
        req.setUpdatedByName(updatedByName);

        SupportResourceResponse updated = supportResourceService.updateStatus(resourceId, req);
        return ResponseEntity.ok(success("Resource marked as On Leave", updated));
    }

    @PutMapping("/{resourceId}/mark-available")
    public ResponseEntity<ApiResponse<SupportResourceResponse>> markAvailable(
            @PathVariable Long resourceId,
            @RequestParam(required = false) Long updatedBy,
            @RequestParam(required = false) String updatedByName) {

        UpdateStatusRequest req = new UpdateStatusRequest();
        req.setStatus(ResourceStatus.AVAILABLE);
        req.setUpdatedBy(updatedBy);
        req.setUpdatedByName(updatedByName);

        SupportResourceResponse updated = supportResourceService.updateStatus(resourceId, req);
        return ResponseEntity.ok(success("Resource marked as Available", updated));
    }

    /**
     * AC-3 & AC-4: Consumed by the ticket auto-assignment engine to exclude
     * unavailable resources. Returns the userIds currently on leave.
     */
    @GetMapping("/on-leave/user-ids")
    public ResponseEntity<ApiResponse<List<Long>>> getUserIdsOnLeave() {
        return ResponseEntity.ok(success("Excluded user ids fetched", supportResourceService.getUserIdsOnLeave()));
    }

    /** Quick eligibility check for a single user before auto-assigning a ticket. */
    @GetMapping("/{userId}/eligible")
    public ResponseEntity<ApiResponse<Boolean>> isEligibleForAssignment(@PathVariable Long userId) {
        return ResponseEntity.ok(success("Eligibility checked", supportResourceService.isUserAvailable(userId)));
    }

    private <T> ApiResponse<T> success(String message, T data) {
        ApiResponse<T> response = new ApiResponse<>();
        response.setSuccess(true);
        response.setMessage(message);
        response.setData(data);
        response.setTimestamp(LocalDateTime.now());
        return response;
    }
}
