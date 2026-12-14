package com.rvz.serviceeverz.workflow.handlers;

import org.kie.api.runtime.process.WorkItem;
import org.kie.api.runtime.process.WorkItemHandler;
import org.kie.api.runtime.process.WorkItemManager;
import org.kie.api.runtime.process.WorkflowProcessInstance;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Component;

import com.rvz.serviceeverz.entity.ChangePlan;
import com.rvz.serviceeverz.entity.FreezeWindow;
import com.rvz.serviceeverz.exception.ChangeManagementException;
import com.rvz.serviceeverz.repository.ChangePlanRepository;
import com.rvz.serviceeverz.repository.FreezeWindowRepository;
import com.rvz.serviceeverz.workflow.WorkflowEngineService;

import java.util.Collections;
import java.util.List;
import java.util.stream.Collectors;

/**
 * Use case #31 — the "Freeze-Window conflict check" decision node inside the CAB process
 * (resources/processes/cab-process.bpmn2, custom task {@code drools:taskName="FreezeConflictCheck"}).
 *
 * Runs automatically (no human interaction, unlike the "ManagerReview"/"ManualOverride"
 * pausing tasks) right after a manager APPROVEs a change plan: it checks the plan's planned
 * execution window against every declared {@link FreezeWindow} for an overlap and sets the
 * {@code conflict} process variable, which the following exclusive gateway
 * ("gwConflict" in the BPMN) uses to route either straight through to implementation, or to
 * the "Manual Override" wait node for a human decision.
 *
 * This node is exactly what replaces the old, purely manual
 * {@code ManagerDecisionRequest}-only handling described in the use case.
 */
@Component
public class FreezeConflictCheckHandler implements WorkItemHandler {

    private final ChangePlanRepository changePlanRepository;
    private final FreezeWindowRepository freezeWindowRepository;
    private final WorkflowEngineService workflowEngineService;

    public FreezeConflictCheckHandler(ChangePlanRepository changePlanRepository,
                                       FreezeWindowRepository freezeWindowRepository,
                                       @Lazy WorkflowEngineService workflowEngineService) {
        this.changePlanRepository = changePlanRepository;
        this.freezeWindowRepository = freezeWindowRepository;
        this.workflowEngineService = workflowEngineService;
    }

    @Override
    public void executeWorkItem(WorkItem workItem, WorkItemManager manager) {
        long processInstanceId = workItem.getProcessInstanceId();
        WorkflowProcessInstance processInstance = workflowEngineService.getProcessInstance(processInstanceId);
        if (processInstance == null) {
            throw new ChangeManagementException("FreezeConflictCheck: process instance " + processInstanceId + " not found.");
        }

        Long changePlanId = (Long) processInstance.getVariable("changePlanId");
        ChangePlan plan = changePlanRepository.findById(changePlanId)
            .orElseThrow(() -> new ChangeManagementException("FreezeConflictCheck: change plan not found: " + changePlanId));

        List<FreezeWindow> overlaps = freezeWindowRepository.findOverlapping(plan.getPlannedStartTime(), plan.getPlannedEndTime());
        boolean conflict = !overlaps.isEmpty();

        processInstance.setVariable("conflict", conflict);
        processInstance.setVariable("conflictSummary", conflict
            ? overlaps.stream().map(w -> w.getReasonCode() != null ? w.getReasonCode().getLabel() : w.getReason())
                       .collect(Collectors.joining("; "))
            : "");

        manager.completeWorkItem(workItem.getId(), Collections.emptyMap());
    }

    @Override
    public void abortWorkItem(WorkItem workItem, WorkItemManager manager) {
        // Automatic, synchronous task — nothing to compensate.
    }
}
