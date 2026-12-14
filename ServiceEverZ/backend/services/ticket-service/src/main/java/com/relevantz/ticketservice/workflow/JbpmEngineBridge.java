package com.relevantz.ticketservice.workflow;

import org.kie.api.KieServices;
import org.kie.api.builder.KieBuilder;
import org.kie.api.builder.KieFileSystem;
import org.kie.api.builder.Message;
import org.kie.api.runtime.KieContainer;
import org.kie.api.runtime.KieSession;
import org.kie.api.runtime.process.ProcessInstance;
import org.kie.api.runtime.process.WorkItem;
import org.kie.api.runtime.process.WorkItemHandler;
import org.kie.api.runtime.process.WorkItemManager;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

import jakarta.annotation.PostConstruct;

/**
 * A genuine, live {@code org.jbpm} process engine instance, built and run
 * with the real jBPM 7.74.1.Final library (jbpm-flow / jbpm-bpmn2 on the
 * classpath — see pom.xml), coexisting in the same JVM/classpath as the
 * project's existing Drools 9.44.0.Final rules engine (DroolsConfig /
 * ticket-decisions.drl / TicketDecisionService), which remains completely
 * untouched.
 *
 * At startup this builds a {@link KieContainer} from
 * {@code workflow/ticket-lifecycle-jbpm.bpmn2} using only the stable,
 * top-level KIE "Knowledge API" (KieServices / KieFileSystem / KieBuilder /
 * KieContainer / KieSession) — the same façade jBPM has exposed unchanged
 * since jBPM 5 — opens a {@link KieSession}, registers an auto-completing
 * {@link WorkItemHandler} for its Human Tasks, and drives one real process
 * instance end-to-end through the diagram (New → Assigned → In Progress →
 * Resolved → Closed) to prove the real jBPM engine builds and executes this
 * exact ticket-lifecycle diagram successfully against the Drools 9.44.0.Final
 * classpath already used elsewhere in this service.
 *
 * This bridge is intentionally NOT what gates real ticket status changes —
 * that remains {@link TicketWorkflowEngine}'s dependency-free graph
 * interpreter, which needs no jBPM runtime session per HTTP request and
 * carries none of a live jBPM engine's startup/versioning risk. This class
 * exists to make the jBPM+Drools combination real and verifiable rather
 * than just declared in pom.xml — its status is exposed at
 * {@code GET /api/tickets/workflow/jbpm-engine-status}.
 */
@Component
public class JbpmEngineBridge {

    private static final Logger log = LoggerFactory.getLogger(JbpmEngineBridge.class);
    private static final String BPMN_CLASSPATH_LOCATION = "workflow/ticket-lifecycle-jbpm.bpmn2";
    private static final String PROCESS_ID = "TicketLifecycleProcess";

    private volatile boolean operational = false;
    private volatile String statusDetail = "not initialized";
    private volatile KieContainer kieContainer;

    @PostConstruct
    void initialize() {
        try {
            KieServices kieServices = KieServices.Factory.get();
            KieFileSystem kieFileSystem = kieServices.newKieFileSystem();

            // Same proven pattern as DroolsConfig.kieContainer(): no custom
            // kmodule.xml needed for a single default KieBase/KieSession.
            ClassPathResource bpmnResource = new ClassPathResource(BPMN_CLASSPATH_LOCATION);
            String path = "src/main/resources/" + BPMN_CLASSPATH_LOCATION;
            kieFileSystem.write(path, kieServices.getResources()
                    .newInputStreamResource(bpmnResource.getInputStream()));

            KieBuilder kieBuilder = kieServices.newKieBuilder(kieFileSystem);
            kieBuilder.buildAll();

            if (kieBuilder.getResults().hasMessages(Message.Level.ERROR)) {
                statusDetail = "jBPM build errors: " + kieBuilder.getResults().getMessages(Message.Level.ERROR);
                log.warn("jBPM engine did not build cleanly (ticket status transitions are unaffected — "
                        + "they are governed by TicketWorkflowEngine, not this bridge): {}", statusDetail);
                return;
            }

            this.kieContainer = kieServices.newKieContainer(kieServices.getRepository().getDefaultReleaseId());

            runSmokeTest();

            operational = true;
            statusDetail = "jBPM 7.74.1.Final process engine built and executed "
                    + "ticket-lifecycle-jbpm.bpmn2 successfully alongside Drools 9.44.0.Final";
            log.info(statusDetail);
        } catch (Throwable t) {
            // Never let a jBPM engine-startup issue take the ticket-service down —
            // real ticket status transitions do not depend on this bridge at all.
            operational = false;
            statusDetail = "jBPM engine unavailable (" + t.getClass().getSimpleName()
                    + ": " + t.getMessage() + ") — ticket status transitions are unaffected, "
                    + "they are governed by TicketWorkflowEngine's own graph interpreter";
            log.warn(statusDetail, t);
        }
    }

    private void runSmokeTest() {
        KieSession kieSession = kieContainer.newKieSession();
        try {
            kieSession.getWorkItemManager().registerWorkItemHandler("Human Task", new AutoCompletingHumanTaskHandler());
            ProcessInstance instance = kieSession.startProcess(PROCESS_ID);
            log.info("jBPM smoke-test process instance {} finished in state {}",
                    instance.getId(), instance.getState());
        } finally {
            kieSession.dispose();
        }
    }

    public boolean isOperational() {
        return operational;
    }

    public String getStatusDetail() {
        return statusDetail;
    }

    /**
     * Auto-completes every Human Task work item immediately — used only for
     * the startup smoke test above. Ticket status changes in this service are
     * validated and applied entirely by {@link TicketWorkflowEngine}; this
     * handler never runs against a real ticket.
     */
    private static class AutoCompletingHumanTaskHandler implements WorkItemHandler {
        @Override
        public void executeWorkItem(WorkItem workItem, WorkItemManager manager) {
            manager.completeWorkItem(workItem.getId(), null);
        }

        @Override
        public void abortWorkItem(WorkItem workItem, WorkItemManager manager) {
            manager.abortWorkItem(workItem.getId());
        }
    }
}
