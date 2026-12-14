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

import com.rvz.serviceeverz.workflow.handlers.FreezeConflictCheckHandler;

import java.util.Collections;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Embeds jBPM as a lightweight, in-process workflow engine (no jbpm-persistence-jpa / no
 * jbpm-human-task-service — see the pom.xml comment for why). Two BPMN2 processes are
 * loaded at startup from the classpath:
 *
 *   - "cabProcess"                  → resources/processes/cab-process.bpmn2                 (use case #31)
 *   - "freezeWindowApprovalProcess" → resources/processes/freeze-window-approval-process.bpmn2 (use case #38)
 *
 * Each call to {@link #startProcess} spins up a brand-new, dedicated {@link KieSession} for
 * that single process instance (this is the standard "self-managed process" embedding
 * pattern for jBPM without a RuntimeManager/persistence unit). Custom "pausing" tasks park
 * the process there until a REST call arrives and calls {@link #signal}, which resumes
 * execution synchronously in the same thread/request.
 *
 * IMPORTANT — durability trade-off: because there is no jBPM persistence unit, the BPMN
 * *token position* of an in-flight process only lives in this JVM's memory and is lost on
 * an application restart. The actual business data (ChangePlan / FreezeWindowApprovalRequest
 * rows, their `status` column, audit logs) is still fully persisted to MySQL by the calling
 * services on every transition, so nothing is silently lost — but a restart mid-approval
 * would require the SP/manager to re-submit that one in-flight item. For a CAB/freeze
 * approval flow (normally resolved within the same deployment's uptime) this is an
 * acceptable, well-documented trade-off; production hardening would swap this for
 * jbpm-persistence-jpa or a Kogito-based engine with an aligned Jakarta/Hibernate 6 stack.
 */
@Service
public class WorkflowEngineService {

    private static final Logger log = LoggerFactory.getLogger(WorkflowEngineService.class);

    public static final String CAB_PROCESS_ID = "cabProcess";
    public static final String FREEZE_APPROVAL_PROCESS_ID = "freezeWindowApprovalProcess";

    private static final String CAB_PROCESS_RESOURCE = "processes/cab-process.bpmn2";
    private static final String FREEZE_APPROVAL_PROCESS_RESOURCE = "processes/freeze-window-approval-process.bpmn2";

    /**
     * One entry per in-flight process, keyed by correlationKey (e.g. "CHANGE-2").
     *
     * IMPORTANT: every process runs in its OWN KieSession, and jBPM numbers process instances
     * per session (each one starts at id 1). The old code keyed the shared maps by process
     * instance id, so different change plans overwrote / removed each other's session
     * ("Workflow session not found for 'CHANGE-2'"). Everything is now keyed by correlationKey,
     * and every session gets its own PausingWorkItemHandler.
     */
    private static final class WorkflowSession {
        final KieSession ksession;
        final PausingWorkItemHandler pausing = new PausingWorkItemHandler();
        volatile long processInstanceId;
        WorkflowSession(KieSession ksession) { this.ksession = ksession; }
    }

    private final Map<String, WorkflowSession> sessions = new ConcurrentHashMap<>();
    // Session currently executing on this thread (lets automatic handlers find their process instance)
    private final ThreadLocal<KieSession> currentSession = new ThreadLocal<>();

    private final FreezeConflictCheckHandler freezeConflictCheckHandler;

    private KieBase kieBase;

    public WorkflowEngineService(FreezeConflictCheckHandler freezeConflictCheckHandler) {
        this.freezeConflictCheckHandler = freezeConflictCheckHandler;
    }

    @PostConstruct
    void init() {
        KieHelper kieHelper = new KieHelper();
        kieHelper.addResource(ResourceFactory.newClassPathResource(CAB_PROCESS_RESOURCE), ResourceType.BPMN2);
        kieHelper.addResource(ResourceFactory.newClassPathResource(FREEZE_APPROVAL_PROCESS_RESOURCE), ResourceType.BPMN2);
        try {
            // KieHelper#build() compiles every added BPMN2 resource and throws a
            // RuntimeException (with the parser/compiler messages) if any of them is invalid —
            // fail fast at application startup rather than on the first process start.
            this.kieBase = kieHelper.build();
        } catch (RuntimeException ex) {
            throw new IllegalStateException("Failed to build jBPM KieBase from BPMN2 process definitions.", ex);
        }
        log.info("jBPM KieBase initialised with processes: {}, {}", CAB_PROCESS_ID, FREEZE_APPROVAL_PROCESS_ID);
    }

    /**
     * Starts a brand-new process instance in its own KieSession. Returns the new process
     * instance id (persisted by the caller for debugging/observability — see
     * ChangePlan#processInstanceId).
     */
    public long startProcess(String processId, String correlationKey, Map<String, Object> params) {
        KieSession ksession = kieBase.newKieSession();
        WorkflowSession ws = new WorkflowSession(ksession);
        registerHandlers(ksession, ws.pausing);

        // A re-submission (e.g. after "Send Back") replaces any stale session for the same key.
        WorkflowSession previous = sessions.put(correlationKey, ws);
        if (previous != null) {
            try { previous.ksession.dispose(); } catch (Exception ignored) { }
        }

        long processInstanceId;
        currentSession.set(ksession);
        try {
            ProcessInstance instance = ksession.startProcess(processId, params);
            processInstanceId = instance.getId();
            ws.processInstanceId = processInstanceId;
        } catch (RuntimeException ex) {
            sessions.remove(correlationKey, ws);
            try { ksession.dispose(); } catch (Exception ignored) { }
            throw ex;
        } finally {
            currentSession.remove();
        }

        cleanupIfFinished(correlationKey, ws);
        log.info("Started jBPM process '{}' (instanceId={}) for correlationKey={}", processId, processInstanceId, correlationKey);
        return processInstanceId;
    }

    /**
     * Resumes a process that is currently parked at the custom task {@code taskName},
     * optionally setting process variables first (e.g. the manager's decision), then
     * completes the paused work item so the process advances synchronously.
     */
    public void signal(String correlationKey, String taskName, Map<String, Object> variablesToSet) {
        WorkflowSession ws = sessions.get(correlationKey);
        if (ws == null) {
            throw new IllegalStateException("No active workflow found for '" + correlationKey + "'.");
        }
        // Serialise concurrent clicks on the same change plan
        synchronized (ws) {
            long processInstanceId = ws.processInstanceId;
            PendingSignal pendingSignal = ws.pausing.takePending(processInstanceId, taskName);
            if (pendingSignal == null) {
                throw new IllegalStateException(
                    "Process for '" + correlationKey + "' is not currently waiting at task '" + taskName + "'.");
            }

            WorkflowProcessInstance processInstance = (WorkflowProcessInstance) ws.ksession.getProcessInstance(processInstanceId);
            if (processInstance == null) {
                throw new IllegalStateException("Process instance is no longer active for '" + correlationKey + "'.");
            }
            if (variablesToSet != null) {
                variablesToSet.forEach(processInstance::setVariable);
            }

            currentSession.set(ws.ksession);
            try {
                pendingSignal.getManager().completeWorkItem(pendingSignal.getWorkItem().getId(), Collections.emptyMap());
            } finally {
                currentSession.remove();
            }

            cleanupIfFinished(correlationKey, ws);
        }
    }

    /** True if the process for {@code correlationKey} is currently parked at {@code taskName}. */
    public boolean isWaitingAt(String correlationKey, String taskName) {
        WorkflowSession ws = sessions.get(correlationKey);
        return ws != null && ws.pausing.isPending(ws.processInstanceId, taskName);
    }

    /** True if there is still a live (non-completed) process instance for this correlation key. */
    public boolean isActive(String correlationKey) {
        return sessions.containsKey(correlationKey);
    }

    /**
     * Looks up the process instance currently executing on this thread, so an automatic
     * (non-pausing) WorkItemHandler such as {@link FreezeConflictCheckHandler} can read/write
     * process variables while it runs. Returns null when called outside a workflow call.
     */
    public WorkflowProcessInstance getProcessInstance(long processInstanceId) {
        KieSession ksession = currentSession.get();
        if (ksession == null) {
            return null;
        }
        return (WorkflowProcessInstance) ksession.getProcessInstance(processInstanceId);
    }

    private void registerHandlers(KieSession ksession, PausingWorkItemHandler pausingHandler) {
        ksession.getWorkItemManager().registerWorkItemHandler("ManagerReview", pausingHandler);
        ksession.getWorkItemManager().registerWorkItemHandler("ManualOverride", pausingHandler);
        ksession.getWorkItemManager().registerWorkItemHandler("Implement", pausingHandler);
        ksession.getWorkItemManager().registerWorkItemHandler("Close", pausingHandler);
        ksession.getWorkItemManager().registerWorkItemHandler("FreezeManagerReview", pausingHandler);
        ksession.getWorkItemManager().registerWorkItemHandler("FreezeConflictCheck", freezeConflictCheckHandler);
    }

    /** If the process instance has run to an end event, tear down its session/bookkeeping. */
    private void cleanupIfFinished(String correlationKey, WorkflowSession ws) {
        if (ws.ksession.getProcessInstance(ws.processInstanceId) == null) {
            // remove(key, value): never removes a newer session registered under the same key
            sessions.remove(correlationKey, ws);
            ws.pausing.forget(ws.processInstanceId);
            ws.ksession.dispose();
            log.info("jBPM process instance {} (correlationKey={}) completed and was disposed", ws.processInstanceId, correlationKey);
        }
    }
}
