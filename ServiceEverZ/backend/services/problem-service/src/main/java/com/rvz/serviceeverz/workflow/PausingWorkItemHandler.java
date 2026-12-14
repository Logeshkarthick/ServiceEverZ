package com.rvz.serviceeverz.workflow;

import org.kie.api.runtime.process.WorkItem;
import org.kie.api.runtime.process.WorkItemHandler;
import org.kie.api.runtime.process.WorkItemManager;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * A single, reusable {@link WorkItemHandler} registered under each ITIL-stage custom task
 * name ("SubmitRca", "ProvideWorkaround", "ApplyPermanentFix", "CloseProblem" — see
 * resources/processes/problem-resolution-process.bpmn2). Rather than completing
 * immediately like a normal service task, it records the work item and leaves the process
 * instance parked there — this is how each "human task" ITIL stage is modelled without
 * pulling in jBPM's full (JPA-based) human-task service.
 *
 * The corresponding REST call (submitRca / provideWorkaround / applyPermanentFix /
 * closeProblem in ProblemServiceImpl) looks the pending work item back up by
 * (processInstanceId, taskName) via WorkflowEngineService#signal and completes it, resuming
 * the process synchronously in the same request.
 */
public class PausingWorkItemHandler implements WorkItemHandler {

    // processInstanceId -> (taskName -> pending work item)
    private final Map<Long, Map<String, PendingSignal>> pending = new ConcurrentHashMap<>();

    @Override
    public void executeWorkItem(WorkItem workItem, WorkItemManager manager) {
        pending.computeIfAbsent(workItem.getProcessInstanceId(), k -> new ConcurrentHashMap<>())
               .put(workItem.getName(), new PendingSignal(workItem, manager));
    }

    @Override
    public void abortWorkItem(WorkItem workItem, WorkItemManager manager) {
        Map<String, PendingSignal> byTask = pending.get(workItem.getProcessInstanceId());
        if (byTask != null) {
            byTask.remove(workItem.getName());
        }
    }

    PendingSignal takePending(long processInstanceId, String taskName) {
        Map<String, PendingSignal> byTask = pending.get(processInstanceId);
        return byTask != null ? byTask.remove(taskName) : null;
    }

    boolean isPending(long processInstanceId, String taskName) {
        Map<String, PendingSignal> byTask = pending.get(processInstanceId);
        return byTask != null && byTask.containsKey(taskName);
    }

    void forget(long processInstanceId) {
        pending.remove(processInstanceId);
    }
}
