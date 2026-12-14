package com.rvz.serviceeverz.service.impl;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.rvz.serviceeverz.dto.request.FreezeApprovalDecisionRequest;
import com.rvz.serviceeverz.dto.request.FreezeWindowApprovalCreateRequest;
import com.rvz.serviceeverz.dto.response.FreezeWindowApprovalResponse;
import com.rvz.serviceeverz.dto.response.UserEmailResponse;
import com.rvz.serviceeverz.entity.FreezeWindow;
import com.rvz.serviceeverz.entity.FreezeWindowApprovalRequest;
import com.rvz.serviceeverz.enums.FreezeApprovalStatus;
import com.rvz.serviceeverz.enums.FreezeReason;
import com.rvz.serviceeverz.exception.ChangeManagementException;
import com.rvz.serviceeverz.feign.UserServiceClient;
import com.rvz.serviceeverz.repository.FreezeWindowApprovalRequestRepository;
import com.rvz.serviceeverz.repository.FreezeWindowRepository;
import com.rvz.serviceeverz.service.EmailComposerService;
import com.rvz.serviceeverz.service.FreezeWindowApprovalService;
import com.rvz.serviceeverz.workflow.WorkflowEngineService;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Use case #38 — Freeze Window Request & Approval.
 *
 * createRequest() starts the jBPM "freezeWindowApprovalProcess" and parks it at the
 * "FreezeManagerReview" node. decide() signals that node; on APPROVED it creates the actual
 * FreezeWindow row (reusing the same notification logic as the direct-create endpoint in
 * FreezeWindowServiceImpl) so it immediately starts blocking conflicting changes.
 */
@Service
public class FreezeWindowApprovalServiceImpl implements FreezeWindowApprovalService {

    private final FreezeWindowApprovalRequestRepository requestRepository;
    private final FreezeWindowRepository freezeWindowRepository;
    private final EmailComposerService emailComposerService;
    private final UserServiceClient userServiceClient;
    private final WorkflowEngineService workflowEngineService;

    public FreezeWindowApprovalServiceImpl(FreezeWindowApprovalRequestRepository requestRepository,
                                            FreezeWindowRepository freezeWindowRepository,
                                            EmailComposerService emailComposerService,
                                            UserServiceClient userServiceClient,
                                            WorkflowEngineService workflowEngineService) {
        this.requestRepository = requestRepository;
        this.freezeWindowRepository = freezeWindowRepository;
        this.emailComposerService = emailComposerService;
        this.userServiceClient = userServiceClient;
        this.workflowEngineService = workflowEngineService;
    }

    @Override
    @Transactional
    public FreezeWindowApprovalResponse createRequest(FreezeWindowApprovalCreateRequest req) {
        if (req.getFreezeEnd().isBefore(req.getFreezeStart())) {
            throw new ChangeManagementException("Freeze end must be after freeze start.");
        }
        if (req.getReasonCode() == FreezeReason.OTHER
                && (req.getReasonDetail() == null || req.getReasonDetail().isBlank())) {
            throw new ChangeManagementException("Reason detail is required when reason is 'Other (please specify)'.");
        }

        FreezeWindowApprovalRequest entity = new FreezeWindowApprovalRequest();
        entity.setReasonCode(req.getReasonCode());
        entity.setReasonDetail(req.getReasonDetail());
        entity.setFreezeStart(req.getFreezeStart());
        entity.setFreezeEnd(req.getFreezeEnd());
        entity.setRequestedByManagerId(req.getRequestedByManagerId());
        entity.setStatus(FreezeApprovalStatus.PENDING_APPROVAL);
        FreezeWindowApprovalRequest saved = requestRepository.save(entity);

        Map<String, Object> params = new HashMap<>();
        params.put("freezeRequestId", saved.getId());
        long processInstanceId = workflowEngineService.startProcess(
            WorkflowEngineService.FREEZE_APPROVAL_PROCESS_ID, correlationKey(saved.getId()), params);
        saved.setProcessInstanceId(processInstanceId);
        saved = requestRepository.save(saved);

        return toResponse(saved);
    }

    @Override
    @Transactional
    public FreezeWindowApprovalResponse decide(Long id, FreezeApprovalDecisionRequest req) {
        FreezeWindowApprovalRequest entity = findById(id);
        if (entity.getStatus() != FreezeApprovalStatus.PENDING_APPROVAL) {
            throw new ChangeManagementException("Decision only allowed on PENDING_APPROVAL requests. Current: " + entity.getStatus());
        }
        if (req.getDecision() != FreezeApprovalStatus.APPROVED && req.getDecision() != FreezeApprovalStatus.REJECTED) {
            throw new ChangeManagementException("Invalid decision. Allowed: APPROVED, REJECTED");
        }

        workflowEngineService.signal(correlationKey(entity.getId()), "FreezeManagerReview",
            Map.of("decision", req.getDecision().name()));

        entity.setStatus(req.getDecision());
        entity.setDecidedByManagerId(req.getDecidedByManagerId());
        entity.setDecisionComment(req.getComment());
        entity.setDecisionAt(LocalDateTime.now());

        if (req.getDecision() == FreezeApprovalStatus.APPROVED) {
            FreezeWindow fw = activateFreezeWindow(entity);
            entity.setActivatedFreezeWindowId(fw.getId());
        }

        FreezeWindowApprovalRequest saved = requestRepository.save(entity);
        return toResponse(saved);
    }

    private FreezeWindow activateFreezeWindow(FreezeWindowApprovalRequest entity) {
        FreezeWindow fw = new FreezeWindow();
        fw.setReasonCode(entity.getReasonCode());
        fw.setReasonDetail(entity.getReasonDetail());
        fw.setReason(entity.getReasonCode() == FreezeReason.OTHER
            ? entity.getReasonDetail()
            : entity.getReasonCode().getLabel());
        fw.setFreezeStart(entity.getFreezeStart());
        fw.setFreezeEnd(entity.getFreezeEnd());
        fw.setCreatedByManagerId(entity.getRequestedByManagerId());
        fw.setNotificationSent(false);
        FreezeWindow saved = freezeWindowRepository.save(fw);

        try {
            List<UserEmailResponse> allUsers = userServiceClient.getAllUsers().getData();
            List<String> allEmails = (allUsers != null ? allUsers.stream() : java.util.stream.Stream.<UserEmailResponse>empty())
                .filter(u -> u.getEmail() != null && !u.getEmail().isBlank())
                .map(UserEmailResponse::getEmail)
                .collect(Collectors.toList());
            emailComposerService.sendFreezeWindowNotification(allEmails, saved);
            saved.setNotificationSent(true);
            freezeWindowRepository.save(saved);
        } catch (Exception ex) {
            // Best-effort notification — the freeze window is still active even if the broadcast fails.
        }
        return saved;
    }

    @Override
    public FreezeWindowApprovalResponse getById(Long id) {
        return toResponse(findById(id));
    }

    @Override
    public List<FreezeWindowApprovalResponse> getAll() {
        return requestRepository.findAll().stream().map(this::toResponse).collect(Collectors.toList());
    }

    @Override
    public List<FreezeWindowApprovalResponse> getPending() {
        return requestRepository.findAllByStatus(FreezeApprovalStatus.PENDING_APPROVAL)
            .stream().map(this::toResponse).collect(Collectors.toList());
    }

    private FreezeWindowApprovalRequest findById(Long id) {
        return requestRepository.findById(id)
            .orElseThrow(() -> new ChangeManagementException("Freeze window approval request not found: " + id));
    }

    private static String correlationKey(Long requestId) {
        return "FREEZE-REQ-" + requestId;
    }

    private FreezeWindowApprovalResponse toResponse(FreezeWindowApprovalRequest e) {
        FreezeWindowApprovalResponse r = new FreezeWindowApprovalResponse();
        r.setId(e.getId());
        r.setReasonCode(e.getReasonCode());
        r.setReasonLabel(e.getReasonCode() != null ? e.getReasonCode().getLabel() : null);
        r.setReasonDetail(e.getReasonDetail());
        r.setFreezeStart(e.getFreezeStart());
        r.setFreezeEnd(e.getFreezeEnd());
        r.setRequestedByManagerId(e.getRequestedByManagerId());
        r.setStatus(e.getStatus());
        r.setDecidedByManagerId(e.getDecidedByManagerId());
        r.setDecisionComment(e.getDecisionComment());
        r.setDecisionAt(e.getDecisionAt());
        r.setActivatedFreezeWindowId(e.getActivatedFreezeWindowId());
        r.setCreatedAt(e.getCreatedAt());

        try {
            UserEmailResponse requester = userServiceClient.getUserById(e.getRequestedByManagerId()).getData();
            if (requester != null) {
                r.setRequestedByManagerName(requester.getFullName());
            }
        } catch (Exception ex) {
            r.setRequestedByManagerName(null);
        }
        if (e.getDecidedByManagerId() != null) {
            try {
                UserEmailResponse decider = userServiceClient.getUserById(e.getDecidedByManagerId()).getData();
                if (decider != null) {
                    r.setDecidedByManagerName(decider.getFullName());
                }
            } catch (Exception ex) {
                r.setDecidedByManagerName(null);
            }
        }
        return r;
    }
}
