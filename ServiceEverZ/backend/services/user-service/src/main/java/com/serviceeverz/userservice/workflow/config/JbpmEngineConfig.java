package com.serviceeverz.userservice.workflow.config;

import org.kie.api.KieServices;
import org.kie.api.builder.KieBuilder;
import org.kie.api.builder.KieFileSystem;
import org.kie.api.builder.Message;
import org.kie.api.builder.ReleaseId;
import org.kie.api.io.ResourceType;
import org.kie.api.runtime.KieContainer;
import org.kie.internal.io.ResourceFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Configures the in-memory jBPM process container used by the user service.
 *
 * The BPMN2 definitions are compiled once when the application starts.
 * A KieSession is intentionally NOT registered as a singleton Spring bean:
 * KieSession is stateful and must not be shared between concurrent requests.
 * Workflow services create and dispose a session per process execution.
 */
@Configuration
public class JbpmEngineConfig {

    private static final String[] PROCESS_RESOURCES = {
            "processes/user-onboarding.bpmn2",
            "processes/user-offboarding.bpmn2"
    };

    @Bean
    public KieContainer workflowKieContainer() {
        KieServices kieServices = KieServices.Factory.get();
        KieFileSystem kfs = kieServices.newKieFileSystem();

        for (String resource : PROCESS_RESOURCES) {
            kfs.write(ResourceFactory.newClassPathResource(resource)
                    .setResourceType(ResourceType.BPMN2));
        }

        KieBuilder kieBuilder = kieServices.newKieBuilder(kfs);
        kieBuilder.buildAll();

        if (kieBuilder.getResults().hasMessages(Message.Level.ERROR)) {
            throw new IllegalStateException(
                    "Failed to build jBPM process definitions: "
                            + kieBuilder.getResults().getMessages());
        }

        ReleaseId releaseId = kieBuilder.getKieModule().getReleaseId();
        return kieServices.newKieContainer(releaseId);
    }
}
