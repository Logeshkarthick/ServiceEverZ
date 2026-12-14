package com.rvz.serviceeverz.knowledgebase.workflow;

import jakarta.annotation.PostConstruct;
import org.kie.api.KieBase;
import org.kie.api.io.ResourceType;
import org.kie.api.runtime.KieSession;
import org.kie.api.runtime.process.ProcessInstance;
import org.kie.api.runtime.process.WorkItem;
import org.kie.api.runtime.process.WorkflowProcessInstance;
import org.kie.internal.io.ResourceFactory;
import org.kie.internal.utils.KieHelper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.HashMap;
import java.util.Map;

/**
 * Thin wrapper around an embedded jBPM engine that drives the KB Article Approval &amp;
 * Publishing process ({@code jbpm/kb-approval.bpmn2}): Draft -> Review -> Approved /
 * Rejected / Sent Back, modelled as a human-task workflow.
 *
 * <p><b>This component is purely additive.</b> It does not alter, replace, or bypass any
 * of the existing {@code KbApproval} / {@code KbArticleVersion} state-machine logic in
 * {@code KnowledgeBaseServiceImpl} — that code is left completely untouched and remains
 * the source of truth for article/version status. This service simply runs a jBPM
 * process instance alongside it, so the same lifecycle is also expressed and audited as
 * a BPMN2 human-task process (with a review task that can be reassigned before a
 * decision is made). If jBPM ever fails to start or complete a task for any reason,
 * {@code decideApproval(..)} still records the approval decision exactly as it did
 * before this feature existed.
 */
@Service
public class KbWorkflowProcessService {

	private static final Logger log = LoggerFactory.getLogger(KbWorkflowProcessService.class);
	private static final String PROCESS_ID = "kb-approval-process";
	private static final String HUMAN_TASK_NODE = "Human Task";

	private final KbHumanTaskWorkItemHandler humanTaskHandler = new KbHumanTaskWorkItemHandler();
	private KieSession kieSession;

	@PostConstruct
	public void init() {
		try {
			KieBase kieBase = new KieHelper()
					.addResource(ResourceFactory.newClassPathResource("jbpm/kb-approval.bpmn2"), ResourceType.BPMN2)
					.build();
			this.kieSession = kieBase.newKieSession();
			this.kieSession.getWorkItemManager().registerWorkItemHandler(HUMAN_TASK_NODE, humanTaskHandler);
			log.info("jBPM engine initialized for process '{}'", PROCESS_ID);
		} catch (Exception e) {
			// Do not prevent the service from starting: the KB approval REST API does not
			// depend on jBPM to function (see class-level note above).
			log.error("Failed to initialize embedded jBPM engine — KB approval workflow will continue to work "
					+ "via the existing state machine, but without jBPM process orchestration", e);
		}
	}

	/**
	 * Starts a new process instance for a version that was just submitted for approval,
	 * and returns the ids of the process instance and the review task it parked at.
	 * Never throws — if jBPM is unavailable, returns an empty result and the caller
	 * proceeds exactly as it did before this feature existed.
	 */
	public synchronized StartedTask startApprovalProcess(Long articleVersionId, Long approvalId, Long reviewerId) {
		if (kieSession == null) {
			return StartedTask.empty();
		}
		try {
			Map<String, Object> params = new HashMap<>();
			params.put("articleVersionId", articleVersionId);
			params.put("approvalId", approvalId);
			params.put("reviewerId", reviewerId);
			ProcessInstance instance = kieSession.startProcess(PROCESS_ID, params);
			WorkItem parkedTask = humanTaskHandler.findActiveTaskForProcessInstance(instance.getId());
			if (parkedTask == null) {
				log.warn("Process instance {} did not park at the review task as expected (state={})",
						instance.getId(), instance.getState());
				return new StartedTask(instance.getId(), null);
			}
			return new StartedTask(instance.getId(), parkedTask.getId());
		} catch (Exception e) {
			log.warn("Could not start jBPM approval process for version {}: {}", articleVersionId, e.getMessage());
			return StartedTask.empty();
		}
	}

	/**
	 * Completes the review human task with the given decision (APPROVED / REJECTED /
	 * SENT_BACK), driving the process instance to its matching end event. Never throws.
	 */
	public synchronized void completeApprovalTask(Long workItemId, String decision) {
		if (kieSession == null || workItemId == null) {
			log.debug("Skipping jBPM task completion (engine unavailable or no workItemId on this approval)");
			return;
		}
		try {
			WorkItem workItem = humanTaskHandler.findPendingTask(workItemId);
			if (workItem == null) {
				log.warn("Could not complete jBPM work item {} because it is not pending in this JVM", workItemId);
				return;
			}

			// The BPMN task has no output mapping for the decision. Set the process
			// variable explicitly before leaving the human task so the exclusive
			// gateway can evaluate the correct outgoing condition.
			org.kie.api.runtime.process.ProcessInstance processInstance =
					kieSession.getProcessInstance(workItem.getProcessInstanceId());
			if (processInstance instanceof WorkflowProcessInstance workflowProcess) {
				workflowProcess.setVariable("decision", decision);
			}

			Map<String, Object> results = new HashMap<>();
			results.put("decision", decision);
			kieSession.getWorkItemManager().completeWorkItem(workItemId, results);
			humanTaskHandler.remove(workItemId);
		} catch (Exception e) {
			log.warn("Could not complete jBPM work item {} (process instance may already be closed): {}", workItemId,
					e.getMessage());
		}
	}

	/**
	 * Reassigns the reviewer on a still-pending review task. This only updates the
	 * in-memory task metadata used for jBPM's own audit trail — the reviewer of record
	 * for the business decision is (and remains) whatever {@code approverId} is passed
	 * into {@code decideApproval(..)}.
	 */
	public synchronized void reassignReviewer(Long workItemId, Long newReviewerId) {
		if (kieSession == null || workItemId == null) {
			return;
		}
		humanTaskHandler.reassign(workItemId, newReviewerId);
	}

	public static final class StartedTask {
		private final Long processInstanceId;
		private final Long workItemId;

		public StartedTask(Long processInstanceId, Long workItemId) {
			this.processInstanceId = processInstanceId;
			this.workItemId = workItemId;
		}

		public static StartedTask empty() {
			return new StartedTask(null, null);
		}

		public Long getProcessInstanceId() {
			return processInstanceId;
		}

		public Long getWorkItemId() {
			return workItemId;
		}
	}
}
