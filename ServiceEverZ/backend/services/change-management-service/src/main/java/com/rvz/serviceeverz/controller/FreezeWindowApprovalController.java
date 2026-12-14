package com.rvz.serviceeverz.controller;

import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import com.rvz.serviceeverz.dto.request.FreezeApprovalDecisionRequest;
import com.rvz.serviceeverz.dto.request.FreezeWindowApprovalCreateRequest;
import com.rvz.serviceeverz.dto.response.ApiResponse;
import com.rvz.serviceeverz.dto.response.FreezeWindowApprovalResponse;
import com.rvz.serviceeverz.service.FreezeWindowApprovalService;

import java.util.List;

/**
 * Use case #38 — Freeze Window Request & Approval (jBPM "freezeWindowApprovalProcess").
 * Separate from /freeze-windows (FreezeWindowController), which still supports directly
 * declaring a freeze window without going through review/approval.
 */
@RestController
@RequestMapping("/api/change-management/freeze-window-requests")
public class FreezeWindowApprovalController {

    private final FreezeWindowApprovalService freezeWindowApprovalService;

    public FreezeWindowApprovalController(FreezeWindowApprovalService freezeWindowApprovalService) {
        this.freezeWindowApprovalService = freezeWindowApprovalService;
    }

    @PostMapping
    public ResponseEntity<ApiResponse<FreezeWindowApprovalResponse>> create(@Valid @RequestBody FreezeWindowApprovalCreateRequest request) {
        return ResponseEntity.ok(new ApiResponse<>(true, "Freeze window request submitted for approval",
            freezeWindowApprovalService.createRequest(request)));
    }

    @PostMapping("/{id}/decision")
    public ResponseEntity<ApiResponse<FreezeWindowApprovalResponse>> decide(@PathVariable Long id,
                                                                             @Valid @RequestBody FreezeApprovalDecisionRequest request) {
        return ResponseEntity.ok(new ApiResponse<>(true, "Decision recorded", freezeWindowApprovalService.decide(id, request)));
    }

    @GetMapping
    public ResponseEntity<ApiResponse<List<FreezeWindowApprovalResponse>>> getAll() {
        return ResponseEntity.ok(new ApiResponse<>(true, "Success", freezeWindowApprovalService.getAll()));
    }

    @GetMapping("/pending")
    public ResponseEntity<ApiResponse<List<FreezeWindowApprovalResponse>>> getPending() {
        return ResponseEntity.ok(new ApiResponse<>(true, "Success", freezeWindowApprovalService.getPending()));
    }

    @GetMapping("/{id}")
    public ResponseEntity<ApiResponse<FreezeWindowApprovalResponse>> getById(@PathVariable Long id) {
        return ResponseEntity.ok(new ApiResponse<>(true, "Success", freezeWindowApprovalService.getById(id)));
    }
}
