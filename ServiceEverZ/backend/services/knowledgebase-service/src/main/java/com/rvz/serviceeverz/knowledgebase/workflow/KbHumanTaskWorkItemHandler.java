package com.rvz.serviceeverz.knowledgebase.workflow;

import org.kie.api.runtime.process.WorkItem;
import org.kie.api.runtime.process.WorkItemHandler;
import org.kie.api.runtime.process.WorkItemManager;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * A minimal, in-memory "Human Task" handler for the embedded jBPM engine used by
 * {@link KbWorkflowProcessService}.
 *
 * Real jBPM human-task deployments run the jbpm-human-task-* services with their own
 * persistence unit (a full task inbox with claim/complete/delegate/reassign APIs). This
 * service intentionally avoids that heavier dependency: KB approvals already have a
 * durable audit trail in {@code kb_approval} / {@code kb_article_version}, so this
 * handler's only job is to:
 *   1. let the process engine "park" at the Review Article node until
 *      KnowledgeBaseServiceImpl#decideApproval(..) completes it, and
 *   2. track which reviewer a still-open task is currently assigned to, so a
 *      reassignment can be recorded before the decision is made.
 *
 * This handler holds state in memory only (per JVM instance). That is consistent with
 * how the rest of the KB approval flow already works — the source of truth for
 * "is a version under review" remains the {@code kb_article_version.state} /
 * {@code kb_approval.status} columns, exactly as before this change. If the service
 * restarts while a review is in flight, the parked process instance is lost, but the
 * existing DB-driven approval flow (which does not depend on jBPM to function) is
 * completely unaffected — decideApproval() will simply log a warning and continue
 * exactly as it did before this feature was added.
 */
public class KbHumanTaskWorkItemHandler implements WorkItemHandler {

	private static final Logger log = LoggerFactory.getLogger(KbHumanTaskWorkItemHandler.class);

	private final Map<Long, WorkItem> pendingTasks = new ConcurrentHashMap<>();
	private final Map<Long, Long> currentAssignee = new ConcurrentHashMap<>();

	@Override
	public void executeWorkItem(WorkItem workItem, WorkItemManager manager) {
		pendingTasks.put(workItem.getId(), workItem);
		Object reviewer = workItem.getParameter("reviewerId");
		if (reviewer != null) {
			currentAssignee.put(workItem.getId(), Long.valueOf(reviewer.toString()));
		}
		log.info("KB review task {} parked for process instance {} (reviewer={})", workItem.getId(),
				workItem.getProcessInstanceId(), reviewer);
		// Intentionally NOT completed here — it stays open until an ITSM Manager decides
		// the approval, at which point KbWorkflowProcessService#completeApprovalTask(..)
		// is invoked from KnowledgeBaseServiceImpl#decideApproval(..).
	}

	@Override
	public void abortWorkItem(WorkItem workItem, WorkItemManager manager) {
		pendingTasks.remove(workItem.getId());
		currentAssignee.remove(workItem.getId());
		log.info("KB review task {} aborted", workItem.getId());
	}

	WorkItem findActiveTaskForProcessInstance(long processInstanceId) {
		return pendingTasks.values().stream()
				.filter(wi -> wi.getProcessInstanceId() == processInstanceId)
				.findFirst()
				.orElse(null);
	}

	WorkItem findPendingTask(Long workItemId) {
		return workItemId == null ? null : pendingTasks.get(workItemId);
	}

	void reassign(Long workItemId, Long newReviewerId) {
		if (pendingTasks.containsKey(workItemId)) {
			currentAssignee.put(workItemId, newReviewerId);
			log.info("KB review task {} reassigned to reviewer {}", workItemId, newReviewerId);
		} else {
			log.warn("Attempted to reassign work item {} but it is not currently pending in this JVM", workItemId);
		}
	}

	Long currentAssignee(Long workItemId) {
		return currentAssignee.get(workItemId);
	}

	void remove(Long workItemId) {
		pendingTasks.remove(workItemId);
		currentAssignee.remove(workItemId);
	}
}
