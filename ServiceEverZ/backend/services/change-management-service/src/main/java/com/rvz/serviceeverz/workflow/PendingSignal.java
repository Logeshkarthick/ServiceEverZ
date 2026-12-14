package com.rvz.serviceeverz.workflow;

import org.kie.api.runtime.process.WorkItem;
import org.kie.api.runtime.process.WorkItemManager;

/**
 * Holds a jBPM {@link WorkItem} that a "pausing" custom task (ManagerReview,
 * ManualOverride, Implement, Close, FreezeManagerReview...) is currently parked at,
 * together with the {@link WorkItemManager} needed to resume it once a human decision
 * arrives through a REST call.
 */
public final class PendingSignal {

    private final WorkItem workItem;
    private final WorkItemManager manager;

    public PendingSignal(WorkItem workItem, WorkItemManager manager) {
        this.workItem = workItem;
        this.manager = manager;
    }

    public WorkItem getWorkItem() {
        return workItem;
    }

    public WorkItemManager getManager() {
        return manager;
    }
}
