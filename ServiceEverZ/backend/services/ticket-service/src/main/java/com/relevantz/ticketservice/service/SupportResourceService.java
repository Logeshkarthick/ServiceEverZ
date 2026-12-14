package com.relevantz.ticketservice.service;

import java.util.List;

import com.relevantz.ticketservice.dto.SupportResourceDtos.CreateSupportResourceRequest;
import com.relevantz.ticketservice.dto.SupportResourceDtos.SupportResourceResponse;
import com.relevantz.ticketservice.dto.SupportResourceDtos.UpdateStatusRequest;
import com.relevantz.ticketservice.model.ResourceStatus;

public interface SupportResourceService {

    List<SupportResourceResponse> getAllResources();

    /**
     * Fetches all SUPPORT_PERSONNEL from role-service + user-service,
     * auto-registers any not yet in our DB, then returns the full merged list.
     * This is what the frontend page calls so the table is never empty.
     */
    List<SupportResourceResponse> getAllResourcesSynced();

    List<SupportResourceResponse> getResourcesByStatus(ResourceStatus status);

    SupportResourceResponse createResource(CreateSupportResourceRequest request);

    SupportResourceResponse updateStatus(Long resourceId, UpdateStatusRequest request);

    /** Used by ticket auto-assignment to filter out unavailable resources. */
    List<Long> getUserIdsOnLeave();

    boolean isUserAvailable(Long userId);
}
