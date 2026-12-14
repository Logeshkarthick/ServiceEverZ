package com.rvz.serviceeverz.service;
import java.util.List;

import com.rvz.serviceeverz.dto.request.CreateChangePlanRequest;
import com.rvz.serviceeverz.dto.request.ManagerDecisionRequest;
import com.rvz.serviceeverz.dto.request.ManualOverrideDecisionRequest;
import com.rvz.serviceeverz.dto.request.UpdateChangePlanRequest;
import com.rvz.serviceeverz.dto.response.ChangeAuditLogResponse;
import com.rvz.serviceeverz.dto.response.ChangePlanResponse;
import com.rvz.serviceeverz.enums.ChangeStatus;

public interface ChangePlanService {
    ChangePlanResponse createChangePlan(CreateChangePlanRequest request);
    ChangePlanResponse updateChangePlan(Long id, UpdateChangePlanRequest request);
    void deleteChangePlan(Long id);

    /** Starts the jBPM "cabProcess" and parks it at the ManagerReview node. */
    ChangePlanResponse submitForApproval(Long id, Long spId);

    /** Signals the ManagerReview node. May advance straight to APPROVED/REJECTED/
     *  REVISION_REQUESTED, or — for an APPROVED decision — run the automatic
     *  Freeze-Window Conflict Check node and land on either APPROVED (no conflict) or
     *  FREEZE_CONFLICT (parked at the Manual Override node). */
    ChangePlanResponse makeDecision(Long id, ManagerDecisionRequest request);

    /** Resolves a FREEZE_CONFLICT plan by signalling the Manual Override node. */
    ChangePlanResponse resolveFreezeConflict(Long id, ManualOverrideDecisionRequest request);

    /** Signals the Implement node once the SP confirms the change has been carried out. */
    ChangePlanResponse markImplemented(Long id, Long actorId);

    /** Signals the Close node, completing the CAB process. */
    ChangePlanResponse closeChange(Long id, Long actorId, String comment);

    ChangePlanResponse getChangePlanById(Long id);
    List<ChangePlanResponse> getAllChangePlans();
    List<ChangePlanResponse> getChangePlansBySpId(Long spId);
    List<ChangePlanResponse> getChangePlansByStatus(ChangeStatus status);
    List<ChangeAuditLogResponse> getAuditLogs(Long changePlanId);
}
