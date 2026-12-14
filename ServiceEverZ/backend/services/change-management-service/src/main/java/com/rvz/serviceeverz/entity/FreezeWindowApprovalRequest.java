package com.rvz.serviceeverz.entity;

import jakarta.persistence.*;
import java.time.LocalDateTime;

import com.rvz.serviceeverz.enums.FreezeApprovalStatus;
import com.rvz.serviceeverz.enums.FreezeReason;

/**
 * Use case #38 — Freeze Window Request & Approval.
 *
 * Separate from the CAB process (ChangePlan): a manager raises a request to declare a
 * freeze window, which must go through review/approval (jBPM
 * "freezeWindowApprovalProcess") before it becomes an active {@link FreezeWindow} that
 * starts blocking conflicting changes.
 */
@Entity
@Table(name = "freeze_window_approval_requests")
public class FreezeWindowApprovalRequest {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Enumerated(EnumType.STRING)
    @Column(name = "reason_code", nullable = false, length = 64)
    private FreezeReason reasonCode;

    @Column(name = "reason_detail", columnDefinition = "TEXT")
    private String reasonDetail;

    @Column(name = "freeze_start", nullable = false)
    private LocalDateTime freezeStart;

    @Column(name = "freeze_end", nullable = false)
    private LocalDateTime freezeEnd;

    @Column(name = "requested_by_manager_id", nullable = false)
    private Long requestedByManagerId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private FreezeApprovalStatus status;

    @Column(name = "decided_by_manager_id")
    private Long decidedByManagerId;

    @Column(name = "decision_comment", columnDefinition = "TEXT")
    private String decisionComment;

    @Column(name = "decision_at")
    private LocalDateTime decisionAt;

    /** Set once APPROVED and the corresponding {@link FreezeWindow} row has been created. */
    @Column(name = "activated_freeze_window_id")
    private Long activatedFreezeWindowId;

    /** jBPM "freezeWindowApprovalProcess" instance id (in-memory engine — see
     *  WorkflowEngineService), kept for debugging/observability. */
    @Column(name = "process_instance_id")
    private Long processInstanceId;

    @Column(name = "created_at", updatable = false)
    private LocalDateTime createdAt;

    @PrePersist
    protected void onCreate() {
        createdAt = LocalDateTime.now();
    }

    public FreezeWindowApprovalRequest() {}

    public Long getId() { return id; }
    public void setId(Long v) { this.id = v; }

    public FreezeReason getReasonCode() { return reasonCode; }
    public void setReasonCode(FreezeReason v) { this.reasonCode = v; }

    public String getReasonDetail() { return reasonDetail; }
    public void setReasonDetail(String v) { this.reasonDetail = v; }

    public LocalDateTime getFreezeStart() { return freezeStart; }
    public void setFreezeStart(LocalDateTime v) { this.freezeStart = v; }

    public LocalDateTime getFreezeEnd() { return freezeEnd; }
    public void setFreezeEnd(LocalDateTime v) { this.freezeEnd = v; }

    public Long getRequestedByManagerId() { return requestedByManagerId; }
    public void setRequestedByManagerId(Long v) { this.requestedByManagerId = v; }

    public FreezeApprovalStatus getStatus() { return status; }
    public void setStatus(FreezeApprovalStatus v) { this.status = v; }

    public Long getDecidedByManagerId() { return decidedByManagerId; }
    public void setDecidedByManagerId(Long v) { this.decidedByManagerId = v; }

    public String getDecisionComment() { return decisionComment; }
    public void setDecisionComment(String v) { this.decisionComment = v; }

    public LocalDateTime getDecisionAt() { return decisionAt; }
    public void setDecisionAt(LocalDateTime v) { this.decisionAt = v; }

    public Long getActivatedFreezeWindowId() { return activatedFreezeWindowId; }
    public void setActivatedFreezeWindowId(Long v) { this.activatedFreezeWindowId = v; }

    public Long getProcessInstanceId() { return processInstanceId; }
    public void setProcessInstanceId(Long v) { this.processInstanceId = v; }

    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime v) { this.createdAt = v; }
}
