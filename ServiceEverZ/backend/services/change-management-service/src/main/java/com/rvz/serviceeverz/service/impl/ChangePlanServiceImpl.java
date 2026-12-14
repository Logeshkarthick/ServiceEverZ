package com.rvz.serviceeverz.service.impl;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.rvz.serviceeverz.dto.request.CreateChangePlanRequest;
import com.rvz.serviceeverz.dto.request.ManagerDecisionRequest;
import com.rvz.serviceeverz.dto.request.ManualOverrideDecisionRequest;
import com.rvz.serviceeverz.dto.request.UpdateChangePlanRequest;
import com.rvz.serviceeverz.dto.response.ChangeAuditLogResponse;
import com.rvz.serviceeverz.dto.response.ChangePlanResponse;
import com.rvz.serviceeverz.dto.response.UserEmailResponse;
import com.rvz.serviceeverz.entity.ChangeAuditLog;
import com.rvz.serviceeverz.entity.ChangePlan;
import com.rvz.serviceeverz.enums.ChangeStatus;
import com.rvz.serviceeverz.exception.ChangeManagementException;
import com.rvz.serviceeverz.feign.UserServiceClient;
import com.rvz.serviceeverz.repository.ChangeAuditLogRepository;
import com.rvz.serviceeverz.repository.ChangePlanRepository;
import com.rvz.serviceeverz.service.ChangePlanService;
import com.rvz.serviceeverz.service.EmailComposerService;
import com.rvz.serviceeverz.entity.FreezeWindow;
import com.rvz.serviceeverz.enums.FreezeReason;
import com.rvz.serviceeverz.repository.FreezeWindowRepository;
import com.rvz.serviceeverz.service.UserLookupService;
import com.rvz.serviceeverz.workflow.WorkflowEngineService;

/**
 * Use case #31 — Change Advisory Board (CAB) Process.
 *
 * The SP/manager-facing REST operations (submit, decision, freeze-conflict resolution,
 * implement, close) each signal the jBPM "cabProcess" instance for this plan
 * (see WorkflowEngineService) and then persist whatever ChangeStatus that transition maps
 * to. The process — not a chain of manual if/else branches — now owns the state machine
 * and the Freeze-Window Conflict Check decision node in particular.
 */
@Service
public class ChangePlanServiceImpl implements ChangePlanService {

    private final ChangePlanRepository changePlanRepository;
    private final ChangeAuditLogRepository auditLogRepository;
    private final EmailComposerService emailComposerService;
    private final UserServiceClient userServiceClient;
    private final WorkflowEngineService workflowEngineService;
    private final UserLookupService userLookupService;
    private final FreezeWindowRepository freezeWindowRepository;

    /** When true, approving a change plan also lists its downtime window under Freeze Windows. */
    @Value("${change.approval.create-freeze-window:true}")
    private boolean createFreezeWindowOnApproval;

    @Value("${notification.manager.user-id}")
    private Long notificationManagerUserId;

    public ChangePlanServiceImpl(ChangePlanRepository changePlanRepository,
                                  ChangeAuditLogRepository auditLogRepository,
                                  EmailComposerService emailComposerService,
                                  UserServiceClient userServiceClient,
                                  WorkflowEngineService workflowEngineService,
                                  UserLookupService userLookupService,
                                  FreezeWindowRepository freezeWindowRepository) {
        this.changePlanRepository = changePlanRepository;
        this.auditLogRepository = auditLogRepository;
        this.emailComposerService = emailComposerService;
        this.userServiceClient = userServiceClient;
        this.workflowEngineService = workflowEngineService;
        this.userLookupService = userLookupService;
        this.freezeWindowRepository = freezeWindowRepository;
    }

    @Override
    @Transactional
    public ChangePlanResponse createChangePlan(CreateChangePlanRequest req) {
        final int maxAttempts = 5;
        ChangePlan saved = null;
        for (int attempt = 1; attempt <= maxAttempts && saved == null; attempt++) {
            ChangePlan plan = new ChangePlan();
            plan.setChangeNumber(generateChangeNumber());
            plan.setTitle(req.getTitle());
            plan.setDescription(req.getDescription());
            plan.setChangeType(req.getChangeType());
            plan.setPriority(req.getPriority());
            plan.setStatus(ChangeStatus.DRAFT);
            plan.setPlannedStartTime(req.getPlannedStartTime());
            plan.setPlannedEndTime(req.getPlannedEndTime());
            plan.setCreatedBySpId(req.getCreatedBySpId());
            plan.setRevisionCount(0);
            try {
                saved = changePlanRepository.saveAndFlush(plan);
            } catch (DataIntegrityViolationException ex) {
                if (attempt == maxAttempts) {
                    throw new ChangeManagementException("Failed to generate a unique change number, please try again.");
                }
                // Another request took this change number first (race on generateChangeNumber) — retry.
            }
        }
        addAuditLog(saved, null, ChangeStatus.DRAFT, req.getCreatedBySpId(), "SP", "Change plan created as DRAFT");
        return toResponse(saved);
    }

    @Override
    @Transactional
    public ChangePlanResponse updateChangePlan(Long id, UpdateChangePlanRequest req) {
        ChangePlan plan = findById(id);
        if (plan.getStatus() != ChangeStatus.DRAFT && plan.getStatus() != ChangeStatus.REVISION_REQUESTED) {
            throw new ChangeManagementException("Cannot edit plan in status: " + plan.getStatus() + ". Only DRAFT or REVISION_REQUESTED allowed.");
        }
        if (req.getTitle() != null)            plan.setTitle(req.getTitle());
        if (req.getDescription() != null)      plan.setDescription(req.getDescription());
        if (req.getChangeType() != null)       plan.setChangeType(req.getChangeType());
        if (req.getPriority() != null)         plan.setPriority(req.getPriority());
        if (req.getPlannedStartTime() != null) plan.setPlannedStartTime(req.getPlannedStartTime());
        if (req.getPlannedEndTime() != null)   plan.setPlannedEndTime(req.getPlannedEndTime());
        return toResponse(changePlanRepository.save(plan));
    }

    @Override
    @Transactional
    public void deleteChangePlan(Long id) {
        ChangePlan plan = findById(id);
        if (plan.getStatus() != ChangeStatus.DRAFT) {
            throw new ChangeManagementException("Only DRAFT plans can be deleted. Current: " + plan.getStatus());
        }
        // Remove the plan's audit log rows first, otherwise the FK on change_audit_logs.change_plan_id
        // blocks the delete (500 "Cannot delete or update a parent row").
        auditLogRepository.deleteByChangePlanId(plan.getId());
        changePlanRepository.delete(plan);
    }

    @Override
    @Transactional
    public ChangePlanResponse submitForApproval(Long id, Long spId) {
        ChangePlan plan = findById(id);
        if (plan.getStatus() != ChangeStatus.DRAFT && plan.getStatus() != ChangeStatus.REVISION_REQUESTED) {
            throw new ChangeManagementException("Cannot submit plan with status: " + plan.getStatus());
        }
        ChangeStatus prev = plan.getStatus();
        if (prev == ChangeStatus.REVISION_REQUESTED) {
            plan.setRevisionCount(plan.getRevisionCount() + 1);
        }
        plan.setStatus(ChangeStatus.PENDING_APPROVAL);
        plan.setSubmittedAt(LocalDateTime.now());
        ChangePlan saved = changePlanRepository.save(plan);

        Map<String, Object> params = new HashMap<>();
        params.put("changePlanId", saved.getId());
        long processInstanceId = workflowEngineService.startProcess(
            WorkflowEngineService.CAB_PROCESS_ID, correlationKey(saved.getId()), params);
        saved.setProcessInstanceId(processInstanceId);
        saved = changePlanRepository.save(saved);

        String note = "Submitted for approval" + (plan.getRevisionCount() > 0 ? " (Revision #" + plan.getRevisionCount() + ")" : "");
        addAuditLog(saved, prev, ChangeStatus.PENDING_APPROVAL, spId, "SP", note);
        notifyManagerOfSubmission(saved, spId);
        return toResponse(saved);
    }

    private void notifyManagerOfSubmission(ChangePlan plan, Long spId) {
        try {
            String managerEmail = userLookupService.resolveEmail(notificationManagerUserId);
            if (managerEmail == null) {
                return;
            }
            String managerName = userLookupService.resolveName(notificationManagerUserId);
            String spName = userLookupService.resolveName(spId);
            emailComposerService.sendChangeRequestToManager(managerEmail,
                managerName != null ? managerName : "Manager", plan,
                spName != null ? spName : "A Support Personnel");
        } catch (Exception ex) {
            // Best-effort: a failed lookup/notification should not block the submission.
        }
    }

    /**
     * An approved change's downtime window is listed under Freeze Windows (it shows as
     * "Upcoming" until it starts), so users and later change plans can see it.
     * The all-users notification is the maintenance mail sent by the caller, so the freeze
     * window is stored as already notified (no second broadcast).
     */
    private void createFreezeWindowForApprovedChange(ChangePlan plan, Long managerId) {
        if (!createFreezeWindowOnApproval || plan.getPlannedStartTime() == null || plan.getPlannedEndTime() == null) {
            return;
        }
        String detail = "Approved change " + plan.getChangeNumber() + " — " + plan.getTitle();
        boolean exists = freezeWindowRepository.findAll().stream()
            .anyMatch(f -> f.getReasonDetail() != null && f.getReasonDetail().startsWith("Approved change " + plan.getChangeNumber() + " "));
        if (exists) {
            return;
        }
        FreezeWindow fw = new FreezeWindow();
        fw.setReasonCode(FreezeReason.PLANNED_MAINTENANCE);
        fw.setReasonDetail(detail);
        fw.setReason(FreezeReason.PLANNED_MAINTENANCE.getLabel() + " — " + detail);
        fw.setFreezeStart(plan.getPlannedStartTime());
        fw.setFreezeEnd(plan.getPlannedEndTime());
        fw.setCreatedByManagerId(managerId != null ? managerId : 1L);
        fw.setNotificationSent(true);
        freezeWindowRepository.save(fw);
    }

    /**
     * Workflow state lives in memory only, so it is lost whenever this service restarts.
     * If a plan is still pending in the database but its workflow is gone, rebuild the workflow
     * and move it to the task the plan is waiting at, so the manager's decision still works.
     */
    private void ensureWorkflowWaitingAt(ChangePlan plan, String taskName) {
        String key = correlationKey(plan.getId());
        if (workflowEngineService.isWaitingAt(key, taskName)) {
            return;
        }
        Map<String, Object> params = new HashMap<>();
        params.put("changePlanId", plan.getId());
        long processInstanceId = workflowEngineService.startProcess(WorkflowEngineService.CAB_PROCESS_ID, key, params);
        plan.setProcessInstanceId(processInstanceId);
        if ("ManualOverride".equals(taskName)) {
            // Replay the earlier manager approval; the freeze check parks the process at ManualOverride again
            workflowEngineService.signal(key, "ManagerReview", Map.of("decision", ChangeStatus.APPROVED.name()));
        }
    }

    @Override
    @Transactional
    public ChangePlanResponse makeDecision(Long id, ManagerDecisionRequest req) {
        ChangePlan plan = findById(id);
        if (plan.getStatus() != ChangeStatus.PENDING_APPROVAL) {
            throw new ChangeManagementException("Decision only allowed on PENDING_APPROVAL plans. Current: " + plan.getStatus());
        }
        if (req.getDecision() != ChangeStatus.APPROVED
                && req.getDecision() != ChangeStatus.REJECTED
                && req.getDecision() != ChangeStatus.REVISION_REQUESTED) {
            throw new ChangeManagementException("Invalid decision. Allowed: APPROVED, REJECTED, REVISION_REQUESTED");
        }
        if ((req.getDecision() == ChangeStatus.REJECTED || req.getDecision() == ChangeStatus.REVISION_REQUESTED)
                && (req.getComment() == null || req.getComment().isBlank())) {
            throw new ChangeManagementException("A comment/reason is required when rejecting or requesting revision.");
        }

        ChangeStatus prev = plan.getStatus();
        String correlationKey = correlationKey(plan.getId());

        // Signal the "ManagerReview" node. If APPROVED, the process automatically runs the
        // FreezeConflictCheck decision node and lands either at "Implement" (no conflict) or
        // parks at "ManualOverride" (conflict) before this call returns.
        ensureWorkflowWaitingAt(plan, "ManagerReview");
        workflowEngineService.signal(correlationKey, "ManagerReview",
            Map.of("decision", req.getDecision().name()));

        ChangeStatus newStatus;
        if (req.getDecision() == ChangeStatus.REJECTED) {
            newStatus = ChangeStatus.REJECTED;
        } else if (req.getDecision() == ChangeStatus.REVISION_REQUESTED) {
            newStatus = ChangeStatus.REVISION_REQUESTED;
        } else if (workflowEngineService.isWaitingAt(correlationKey, "ManualOverride")) {
            newStatus = ChangeStatus.FREEZE_CONFLICT;
        } else {
            newStatus = ChangeStatus.APPROVED;
        }

        plan.setStatus(newStatus);
        plan.setManagerComment(req.getComment());
        plan.setDecisionAt(LocalDateTime.now());
        ChangePlan saved = changePlanRepository.save(plan);
        addAuditLog(saved, prev, newStatus, req.getManagerId(), "ITSM_MANAGER", req.getComment());

        // Notifications are best-effort: a mail/user-service problem must never undo the decision
        String spEmail = userLookupService.resolveEmail(plan.getCreatedBySpId());
        String spName = userLookupService.resolveName(plan.getCreatedBySpId());
        if (spName == null) spName = "Support Personnel";

        try {
        switch (newStatus) {
            case APPROVED:
                emailComposerService.sendApprovalNotificationToSp(spEmail, spName, saved);
                emailComposerService.sendMaintenanceNotificationToAllUsers(userLookupService.allUserEmails(), saved);
                createFreezeWindowForApprovedChange(saved, req.getManagerId());
                break;
            case REJECTED:
                emailComposerService.sendRejectionNotificationToSp(spEmail, spName, saved);
                break;
            case REVISION_REQUESTED:
                emailComposerService.sendRevisionRequestedToSp(spEmail, spName, saved);
                break;
            case FREEZE_CONFLICT:
                // Approved by the manager but blocked by an overlapping freeze window; a manual
                // override decision is required before implementation can proceed. No broadcast
                // email yet — the change is not actually approved-to-run until that's resolved.
                break;
            default:
                break;
        }
        } catch (Exception ex) {
            org.slf4j.LoggerFactory.getLogger(ChangePlanServiceImpl.class)
                .warn("Decision saved but notification failed for {}: {}", saved.getChangeNumber(), ex.getMessage());
        }
        return toResponse(saved);
    }

    @Override
    @Transactional
    public ChangePlanResponse resolveFreezeConflict(Long id, ManualOverrideDecisionRequest req) {
        ChangePlan plan = findById(id);
        if (plan.getStatus() != ChangeStatus.FREEZE_CONFLICT) {
            throw new ChangeManagementException("Manual override only allowed on FREEZE_CONFLICT plans. Current: " + plan.getStatus());
        }
        String correlationKey = correlationKey(plan.getId());
        boolean proceed = Boolean.TRUE.equals(req.getProceed());
        ensureWorkflowWaitingAt(plan, "ManualOverride");
        if (workflowEngineService.isWaitingAt(correlationKey, "ManualOverride")) {
            workflowEngineService.signal(correlationKey, "ManualOverride", Map.of("overrideProceed", proceed));
        }

        ChangeStatus prev = plan.getStatus();
        ChangeStatus newStatus = proceed ? ChangeStatus.APPROVED : ChangeStatus.CANCELLED;
        plan.setStatus(newStatus);
        plan.setManagerComment(req.getComment());
        ChangePlan saved = changePlanRepository.save(plan);
        addAuditLog(saved, prev, newStatus, req.getManagerId(), "ITSM_MANAGER",
            (proceed ? "Manual override — proceeding despite freeze window conflict: " : "Manual override — cancelled due to freeze window conflict: ")
                + (req.getComment() != null ? req.getComment() : ""));

        String spEmail = userLookupService.resolveEmail(plan.getCreatedBySpId());
        String spName = userLookupService.resolveName(plan.getCreatedBySpId());
        if (spName == null) spName = "Support Personnel";
        try {
            if (proceed) {
                emailComposerService.sendApprovalNotificationToSp(spEmail, spName, saved);
                emailComposerService.sendMaintenanceNotificationToAllUsers(userLookupService.allUserEmails(), saved);
                createFreezeWindowForApprovedChange(saved, req.getManagerId());
            } else {
                emailComposerService.sendRejectionNotificationToSp(spEmail, spName, saved);
            }
        } catch (Exception ex) {
            org.slf4j.LoggerFactory.getLogger(ChangePlanServiceImpl.class)
                .warn("Override saved but notification failed for {}: {}", saved.getChangeNumber(), ex.getMessage());
        }
        return toResponse(saved);
    }

    @Override
    @Transactional
    public ChangePlanResponse markImplemented(Long id, Long actorId) {
        ChangePlan plan = findById(id);
        if (plan.getStatus() != ChangeStatus.APPROVED) {
            throw new ChangeManagementException("Only APPROVED plans can be marked as implemented. Current: " + plan.getStatus());
        }
        String correlationKey = correlationKey(plan.getId());
        workflowEngineService.signal(correlationKey, "Implement", Map.of());

        ChangeStatus prev = plan.getStatus();
        plan.setStatus(ChangeStatus.IMPLEMENTED);
        ChangePlan saved = changePlanRepository.save(plan);
        addAuditLog(saved, prev, ChangeStatus.IMPLEMENTED, actorId, "SP", "Implementation completed");
        return toResponse(saved);
    }

    @Override
    @Transactional
    public ChangePlanResponse closeChange(Long id, Long actorId, String comment) {
        ChangePlan plan = findById(id);
        if (plan.getStatus() != ChangeStatus.IMPLEMENTED) {
            throw new ChangeManagementException("Only IMPLEMENTED plans can be closed. Current: " + plan.getStatus());
        }
        String correlationKey = correlationKey(plan.getId());
        workflowEngineService.signal(correlationKey, "Close", Map.of());

        ChangeStatus prev = plan.getStatus();
        plan.setStatus(ChangeStatus.CLOSED);
        ChangePlan saved = changePlanRepository.save(plan);
        addAuditLog(saved, prev, ChangeStatus.CLOSED, actorId, "ITSM_MANAGER",
            comment != null ? comment : "Change closed");
        return toResponse(saved);
    }

    @Override public ChangePlanResponse getChangePlanById(Long id) { return toResponse(findById(id)); }
    @Override public List<ChangePlanResponse> getAllChangePlans() { return changePlanRepository.findAll().stream().map(this::toResponse).collect(Collectors.toList()); }
    @Override public List<ChangePlanResponse> getChangePlansBySpId(Long spId) { return changePlanRepository.findAllByCreatedBySpId(spId).stream().map(this::toResponse).collect(Collectors.toList()); }
    @Override public List<ChangePlanResponse> getChangePlansByStatus(ChangeStatus status) { return changePlanRepository.findAllByStatus(status).stream().map(this::toResponse).collect(Collectors.toList()); }
    @Override public List<ChangeAuditLogResponse> getAuditLogs(Long changePlanId) {
        findById(changePlanId);
        return auditLogRepository.findAllByChangePlanIdOrderByPerformedAtAsc(changePlanId).stream().map(this::toAuditResponse).collect(Collectors.toList());
    }

    private ChangePlan findById(Long id) {
        return changePlanRepository.findById(id).orElseThrow(() -> new ChangeManagementException("Change plan not found: " + id));
    }

    private static String correlationKey(Long changePlanId) {
        return "CHANGE-" + changePlanId;
    }

    private void addAuditLog(ChangePlan plan, ChangeStatus from, ChangeStatus to, Long userId, String role, String comment) {
        ChangeAuditLog log = new ChangeAuditLog();
        log.setChangePlan(plan);
        log.setFromStatus(from != null ? from : to);
        log.setToStatus(to);
        log.setPerformedByUserId(userId);
        log.setPerformedByRole(role);
        log.setComment(comment);
        auditLogRepository.save(log);
    }

    private String generateChangeNumber() {
        String datePart = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd"));
        String prefix = "CHG-" + datePart + "-";
        List<ChangePlan> todaysPlans = changePlanRepository.findAllByChangeNumberStartingWithOrderByChangeNumberDesc(prefix);
        int next = 1;
        if (!todaysPlans.isEmpty()) {
            String lastNumber = todaysPlans.get(0).getChangeNumber();
            try {
                next = Integer.parseInt(lastNumber.substring(prefix.length())) + 1;
            } catch (NumberFormatException | IndexOutOfBoundsException ex) {
                next = todaysPlans.size() + 1;
            }
        }
        return String.format("%s%03d", prefix, next);
    }

    private ChangePlanResponse toResponse(ChangePlan p) {
        ChangePlanResponse r = new ChangePlanResponse();
        r.setId(p.getId());
        r.setChangeNumber(p.getChangeNumber());
        r.setTitle(p.getTitle());
        r.setDescription(p.getDescription());
        r.setChangeType(p.getChangeType());
        r.setPriority(p.getPriority());
        r.setStatus(p.getStatus());
        r.setPlannedStartTime(p.getPlannedStartTime());
        r.setPlannedEndTime(p.getPlannedEndTime());
        r.setSubmittedAt(p.getSubmittedAt());
        r.setDecisionAt(p.getDecisionAt());
        r.setManagerComment(p.getManagerComment());
        r.setRevisionCount(p.getRevisionCount());
        r.setCreatedAt(p.getCreatedAt());
        r.setUpdatedAt(p.getUpdatedAt());
        r.setCreatedBySpId(p.getCreatedBySpId());

        r.setCreatedBySpName(resolveUserName(p.getCreatedBySpId()));
        r.setCreatedBySpEmail(resolveUserField(p.getCreatedBySpId(), "email"));

        return r;
    }

    private ChangeAuditLogResponse toAuditResponse(ChangeAuditLog l) {
        ChangeAuditLogResponse r = new ChangeAuditLogResponse();
        r.setId(l.getId());
        r.setFromStatus(l.getFromStatus());
        r.setToStatus(l.getToStatus());
        r.setPerformedByUserId(l.getPerformedByUserId());
        r.setPerformedByRole(l.getPerformedByRole());
        r.setComment(l.getComment());
        r.setPerformedAt(l.getPerformedAt());

        r.setPerformedByUserName(resolveUserName(l.getPerformedByUserId()));

        return r;
    }

    /** Display name of a user, or null if it cannot be resolved. */
    private String resolveUserName(Long userId) {
        String n = resolveUserField(userId, "fullName");
        if (n == null) n = resolveUserField(userId, "name");
        if (n == null) n = resolveUserField(userId, "username");
        return n;
    }

    /**
     * Reads one text field of a user from user-service. Accepts both a plain user JSON
     * and one wrapped in {"data": {...}}.
     */
    private String resolveUserField(Long userId, String field) {
        if (userId == null) return null;
        try {
            com.fasterxml.jackson.databind.JsonNode node = userServiceClient.getUserNode(userId);
            if (node == null) return null;
            if (node.has("data") && node.get("data").isObject()) node = node.get("data");
            com.fasterxml.jackson.databind.JsonNode v = node.get(field);
            if (v != null && !v.isNull() && !v.asText().isBlank()) return v.asText();
            if ("fullName".equals(field)) {
                String first = node.hasNonNull("firstName") ? node.get("firstName").asText() : "";
                String last  = node.hasNonNull("lastName")  ? node.get("lastName").asText()  : "";
                String full  = (first + " " + last).trim();
                return full.isEmpty() ? null : full;
            }
            return null;
        } catch (Exception ex) {
            return null;
        }
    }
}
