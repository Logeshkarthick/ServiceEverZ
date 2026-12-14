package com.rvz.serviceeverz.workflow;

import org.kie.api.runtime.process.WorkItem;
import org.kie.api.runtime.process.WorkItemHandler;
import org.kie.api.runtime.process.WorkItemManager;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * A single, reusable {@link WorkItemHandler} registered under several custom task names
 * ("ManagerReview", "ManualOverride", "Implement", "Close", "FreezeManagerReview" — see the
 * two BPMN2 process definitions under resources/processes). Instead of completing
 * immediately like a normal service task, it simply records the work item and leaves the
 * process instance parked there — that's how these BPMN "human interaction" points are
 * modelled without pulling in jBPM's full (JPA-based) human-task service.
 *
 * A later REST call (see WorkflowEngineService#signal) looks the pending work item back up
 * by (processInstanceId, taskName) and completes it, resuming the process synchronously in
 * the same request.
 */
public class PausingWorkItemHandler implements WorkItemHandler {

    // processInstanceId -> (taskName -> pending work item)
    private final Map<Long, Map<String, PendingSignal>> pending = new ConcurrentHashMap<>();

    @Override
    public void executeWorkItem(WorkItem workItem, WorkItemManager manager) {
        pending.computeIfAbsent(workItem.getProcessInstanceId(), k -> new ConcurrentHashMap<>())
               .put(workItem.getName(), new PendingSignal(workItem, manager));
        // Intentionally do NOT call manager.completeWorkItem(...) here — the process must
        // stay parked at this node until WorkflowEngineService#signal resumes it.
    }

    @Override
    public void abortWorkItem(WorkItem workItem, WorkItemManager manager) {
        Map<String, PendingSignal> byTask = pending.get(workItem.getProcessInstanceId());
        if (byTask != null) {
            byTask.remove(workItem.getName());
        }
    }

    /** Removes and returns the pending signal for (processInstanceId, taskName), or null. */
    PendingSignal takePending(long processInstanceId, String taskName) {
        Map<String, PendingSignal> byTask = pending.get(processInstanceId);
        return byTask != null ? byTask.remove(taskName) : null;
    }

    /** True if the process instance is currently parked at the given custom task name. */
    boolean isPending(long processInstanceId, String taskName) {
        Map<String, PendingSignal> byTask = pending.get(processInstanceId);
        return byTask != null && byTask.containsKey(taskName);
    }

    /** Drops all bookkeeping for a finished/disposed process instance. */
    void forget(long processInstanceId) {
        pending.remove(processInstanceId);
    }
}
