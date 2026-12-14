package com.rvz.serviceeverz.service;

import java.util.List;

import com.rvz.serviceeverz.dto.request.FreezeApprovalDecisionRequest;
import com.rvz.serviceeverz.dto.request.FreezeWindowApprovalCreateRequest;
import com.rvz.serviceeverz.dto.response.FreezeWindowApprovalResponse;

/**
 * Use case #38 — Freeze Window Request & Approval, driven by the jBPM
 * "freezeWindowApprovalProcess" (see WorkflowEngineService).
 */
public interface FreezeWindowApprovalService {
    FreezeWindowApprovalResponse createRequest(FreezeWindowApprovalCreateRequest request);
    FreezeWindowApprovalResponse decide(Long id, FreezeApprovalDecisionRequest request);
    FreezeWindowApprovalResponse getById(Long id);
    List<FreezeWindowApprovalResponse> getAll();
    List<FreezeWindowApprovalResponse> getPending();
}
