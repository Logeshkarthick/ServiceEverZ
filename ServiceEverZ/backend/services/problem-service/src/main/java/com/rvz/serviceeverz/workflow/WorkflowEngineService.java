package com.rvz.serviceeverz.workflow;

import org.kie.api.KieBase;
import org.kie.api.io.ResourceType;
import org.kie.api.runtime.KieSession;
import org.kie.api.runtime.process.ProcessInstance;
import org.kie.api.runtime.process.WorkflowProcessInstance;
import org.kie.internal.io.ResourceFactory;
import org.kie.internal.utils.KieHelper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import jakarta.annotation.PostConstruct;

import java.util.Collections;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Use case #31 (Problem Service) — Problem-to-Known-Error Resolution.
 *
 * Embeds jBPM as a lightweight, in-process workflow engine (no jbpm-persistence-jpa / no
 * jbpm-human-task-service — see the pom.xml comment for why: those pull in a
 * javax.persistence + Hibernate 5 stack that clashes with this service's own Jakarta EE /
 * Hibernate 6 JPA entities). Two BPMN2 processes are loaded at startup from the classpath:
 *
 *   - "problemResolutionProcess"  → resources/processes/problem-resolution-process.bpmn2
 *        Problem Logged → RCA → Workaround Published → Known Error Recorded (Permanent Fix)
 *        → Closure, modelled as a long-running process with a human-task wait state at each
 *        ITIL stage (SubmitRca / ProvideWorkaround / ApplyPermanentFix / CloseProblem).
 *
 *   - "problemIncidentLinkProcess" → resources/processes/problem-incident-link-process.bpmn2
 *        A short-lived sub-process spawned once per ProblemIncidentLink, independent of the
 *        main resolution process's token position — it records the link event and completes
 *        immediately (no wait states), demonstrating the "sub-process links to related
 *        Incidents" part of the use case without blocking the main flow.
 *
 * Same durability trade-off as documented in the change-management-service's
 * WorkflowEngineService: an in-flight process's *token position* is in-memory only and does
 * not survive an app restart, but the actual Problem/KnownErrorRecord/ProblemIncidentLink
 * rows are always fully persisted to MySQL by the calling service on every transition.
 */
@Service
public class WorkflowEngineService {

    private static final Logger log = LoggerFactory.getLogger(WorkflowEngineService.class);

    public static final String PROBLEM_RESOLUTION_PROCESS_ID = "problemResolutionProcess";
    public static final String PROBLEM_INCIDENT_LINK_PROCESS_ID = "problemIncidentLinkProcess";

    // The problemResolutionProcess's linear wait-chain, in order. Used by signal() to
    // self-heal: if the in-memory session for a correlationKey is missing (e.g. app restart),
    // a fresh process instance is started and fast-forwarded through every stage up to (but
    // not including) the one currently being signalled, before completing it as normal. This
    // reconstructs the *token position* only — the actual Problem/KER data was always safely
    // persisted to MySQL by ProblemServiceImpl regardless of workflow session state.
    private static final java.util.List<String> ORDERED_STAGES =
        java.util.List.of("SubmitRca", "ProvideWorkaround", "ApplyPermanentFix", "CloseProblem");

    private static final String PROBLEM_RESOLUTION_PROCESS_RESOURCE = "processes/problem-resolution-process.bpmn2";
    private static final String PROBLEM_INCIDENT_LINK_PROCESS_RESOURCE = "processes/problem-incident-link-process.bpmn2";

    private final PausingWorkItemHandler pausingHandler = new PausingWorkItemHandler();
    private final Map<String, Long> processInstanceByCorrelationKey = new ConcurrentHashMap<>();
    private final Map<Long, KieSession> sessionByProcessInstanceId = new ConcurrentHashMap<>();

    private KieBase kieBase;

    @PostConstruct
    void init() {
        KieHelper kieHelper = new KieHelper();
        kieHelper.addResource(ResourceFactory.newClassPathResource(PROBLEM_RESOLUTION_PROCESS_RESOURCE), ResourceType.BPMN2);
        kieHelper.addResource(ResourceFactory.newClassPathResource(PROBLEM_INCIDENT_LINK_PROCESS_RESOURCE), ResourceType.BPMN2);
        try {
            // KieHelper#build() compiles every added BPMN2 resource and throws a
            // RuntimeException (with the parser/compiler messages) if any of them is
            // invalid — fail fast at application startup rather than on the first process start.
            this.kieBase = kieHelper.build();
        } catch (RuntimeException ex) {
            throw new IllegalStateException("Failed to build jBPM KieBase from BPMN2 process definitions.", ex);
        }
        log.info("jBPM KieBase initialised with processes: {}, {}",
            PROBLEM_RESOLUTION_PROCESS_ID, PROBLEM_INCIDENT_LINK_PROCESS_ID);
    }

    /**
     * Starts a brand-new process instance and registers all the custom WorkItemHandlers it
     * may reach. Returns the new process instance id (persisted by the caller for
     * debugging/observability — see Problem#processInstanceId). If the process runs straight
     * through to an end event with no wait states (e.g. "problemIncidentLinkProcess"), the
     * session is disposed before this method even returns.
     */
    public long startProcess(String processId, String correlationKey, Map<String, Object> params) {
        KieSession ksession = kieBase.newKieSession();
        registerHandlers(ksession);

        ProcessInstance instance = ksession.startProcess(processId, params);
        long processInstanceId = instance.getId();

        sessionByProcessInstanceId.put(processInstanceId, ksession);
        processInstanceByCorrelationKey.put(correlationKey, processInstanceId);

        cleanupIfFinished(correlationKey, processInstanceId, ksession);
        log.info("Started jBPM process '{}' (instanceId={}) for correlationKey={}", processId, processInstanceId, correlationKey);
        return processInstanceId;
    }

    /**
     * Resumes a process that is currently parked at the custom task {@code taskName},
     * optionally setting process variables first, then completes the paused work item so the
     * process advances synchronously.
     *
     * Self-healing: if no in-memory session exists for {@code correlationKey} (most commonly
     * because the app restarted since the process was started — see class javadoc on the
     * durability trade-off), a fresh process instance is transparently started using
     * {@code restartParams} and fast-forwarded through every ORDERED_STAGES entry before
     * {@code taskName}, so the caller's request still succeeds and the workflow's token
     * position is restored to where it should be. This never throws for a missing/stale
     * session — the same guarantees as before are preserved for a genuinely-invalid signal
     * (e.g. signalling a task the process was never going to reach), which still throws.
     *
     * @param restartParams parameters to start a fresh process instance with, if recovery is
     *                       needed (typically just {@code Map.of("problemId", problemId)}).
     */
    public void signal(String correlationKey, String taskName, Map<String, Object> variablesToSet,
            Map<String, Object> restartParams) {
        Long processInstanceId = processInstanceByCorrelationKey.get(correlationKey);
        KieSession ksession = processInstanceId != null ? sessionByProcessInstanceId.get(processInstanceId) : null;

        if (processInstanceId == null || ksession == null) {
            log.warn("No live workflow session for correlationKey={} (task='{}') — recovering by starting a "
                    + "fresh process instance and fast-forwarding through prior stages. The underlying data "
                    + "was already persisted to MySQL by the caller, so this only restores the workflow's "
                    + "internal token position.", correlationKey, taskName);
            processInstanceId = recoverSession(correlationKey, taskName, restartParams);
            ksession = sessionByProcessInstanceId.get(processInstanceId);
        }

        // A live session exists but it may be parked at an EARLIER stage than the one being
        // signalled — e.g. a reopened problem restarts the process at "SubmitRca", yet the
        // support person can go straight to "CloseProblem" because the RCA / workaround / fix
        // were already captured before the problem was closed. Advance through the earlier
        // stages so the target stage becomes the pending one.
        if (!pausingHandler.isPending(processInstanceId, taskName)) {
            fastForwardToStage(processInstanceId, correlationKey, taskName);
        }

        PendingSignal pendingSignal = pausingHandler.takePending(processInstanceId, taskName);
        if (pendingSignal == null) {
            throw new IllegalStateException(
                "Process for '" + correlationKey + "' is not currently waiting at task '" + taskName + "'.");
        }

        WorkflowProcessInstance processInstance = (WorkflowProcessInstance) ksession.getProcessInstance(processInstanceId);
        if (processInstance == null) {
            throw new IllegalStateException("Process instance is no longer active for '" + correlationKey + "'.");
        }
        if (variablesToSet != null) {
            variablesToSet.forEach(processInstance::setVariable);
        }

        pendingSignal.getManager().completeWorkItem(pendingSignal.getWorkItem().getId(), Collections.emptyMap());

        cleanupIfFinished(correlationKey, processInstanceId, ksession);
    }

    /**
     * Completes, in order, every ORDERED_STAGES work item that comes before {@code targetTaskName}
     * and is currently pending, so the (strictly linear) process ends up parked at
     * {@code targetTaskName}. Stages that are not pending are skipped because the process has
     * already moved past them. If the process is already beyond the target (or the target is
     * unknown) nothing is completed and the caller's normal "not waiting at task" error applies.
     */
    private void fastForwardToStage(long processInstanceId, String correlationKey, String targetTaskName) {
        int targetIndex = ORDERED_STAGES.indexOf(targetTaskName);
        for (int i = 0; i < targetIndex; i++) {
            String priorStage = ORDERED_STAGES.get(i);
            PendingSignal pending = pausingHandler.takePending(processInstanceId, priorStage);
            if (pending != null) {
                log.info("Fast-forwarding correlationKey={} past stage '{}' to reach '{}'",
                        correlationKey, priorStage, targetTaskName);
                pending.getManager().completeWorkItem(pending.getWorkItem().getId(), Collections.emptyMap());
            }
        }
    }

    /** Back-compat overload — no recovery params, so a missing session still throws as before. */
    public void signal(String correlationKey, String taskName, Map<String, Object> variablesToSet) {
        Long processInstanceId = processInstanceByCorrelationKey.get(correlationKey);
        if (processInstanceId == null) {
            throw new IllegalStateException("No active workflow found for '" + correlationKey + "'.");
        }
        KieSession ksession = sessionByProcessInstanceId.get(processInstanceId);
        if (ksession == null) {
            throw new IllegalStateException("Workflow session not found for '" + correlationKey + "'.");
        }
        PendingSignal pendingSignal = pausingHandler.takePending(processInstanceId, taskName);
        if (pendingSignal == null) {
            throw new IllegalStateException(
                "Process for '" + correlationKey + "' is not currently waiting at task '" + taskName + "'.");
        }

        WorkflowProcessInstance processInstance = (WorkflowProcessInstance) ksession.getProcessInstance(processInstanceId);
        if (processInstance == null) {
            throw new IllegalStateException("Process instance is no longer active for '" + correlationKey + "'.");
        }
        if (variablesToSet != null) {
            variablesToSet.forEach(processInstance::setVariable);
        }

        pendingSignal.getManager().completeWorkItem(pendingSignal.getWorkItem().getId(), Collections.emptyMap());

        cleanupIfFinished(correlationKey, processInstanceId, ksession);
    }

    /**
     * Starts a brand-new process instance for {@code correlationKey} and completes every
     * ORDERED_STAGES work item that comes before {@code targetTaskName}, leaving the process
     * parked exactly at {@code targetTaskName} — i.e. in the same position the original,
     * lost session would have been in. Returns the new process instance id.
     */
    private long recoverSession(String correlationKey, String targetTaskName, Map<String, Object> restartParams) {
        int targetIndex = ORDERED_STAGES.indexOf(targetTaskName);
        if (targetIndex < 0) {
            throw new IllegalStateException("Unknown workflow stage '" + targetTaskName + "' — cannot recover session for '"
                    + correlationKey + "'.");
        }

        long processInstanceId = startProcess(PROBLEM_RESOLUTION_PROCESS_ID, correlationKey,
                restartParams != null ? restartParams : Map.of());
        KieSession ksession = sessionByProcessInstanceId.get(processInstanceId);

        for (int i = 0; i < targetIndex; i++) {
            String priorStage = ORDERED_STAGES.get(i);
            PendingSignal pending = pausingHandler.takePending(processInstanceId, priorStage);
            if (pending == null) {
                // Process didn't park where expected — bail out rather than leaving a corrupt
                // in-memory instance behind.
                throw new IllegalStateException("Could not recover workflow session for '" + correlationKey
                        + "': expected process to be waiting at '" + priorStage + "' during fast-forward.");
            }
            pending.getManager().completeWorkItem(pending.getWorkItem().getId(), Collections.emptyMap());
        }

        log.info("Recovered workflow session for correlationKey={}: fast-forwarded through {} prior stage(s), "
                + "now parked at '{}'", correlationKey, targetIndex, targetTaskName);
        return processInstanceId;
    }

    /** True if the process for {@code correlationKey} is currently parked at {@code taskName}. */
    public boolean isWaitingAt(String correlationKey, String taskName) {
        Long processInstanceId = processInstanceByCorrelationKey.get(correlationKey);
        return processInstanceId != null && pausingHandler.isPending(processInstanceId, taskName);
    }

    /** True if there is still a live (non-completed) process instance for this correlation key. */
    public boolean isActive(String correlationKey) {
        return processInstanceByCorrelationKey.containsKey(correlationKey);
    }

    private void registerHandlers(KieSession ksession) {
        ksession.getWorkItemManager().registerWorkItemHandler("SubmitRca", pausingHandler);
        ksession.getWorkItemManager().registerWorkItemHandler("ProvideWorkaround", pausingHandler);
        ksession.getWorkItemManager().registerWorkItemHandler("ApplyPermanentFix", pausingHandler);
        ksession.getWorkItemManager().registerWorkItemHandler("CloseProblem", pausingHandler);
    }

    /** If the process instance has run to an end event, tear down its session/bookkeeping. */
    private void cleanupIfFinished(String correlationKey, long processInstanceId, KieSession ksession) {
        if (ksession.getProcessInstance(processInstanceId) == null) {
            sessionByProcessInstanceId.remove(processInstanceId);
            processInstanceByCorrelationKey.remove(correlationKey);
            pausingHandler.forget(processInstanceId);
            ksession.dispose();
            log.info("jBPM process instance {} (correlationKey={}) completed and was disposed", processInstanceId, correlationKey);
        }
    }
}
