package com.relevantz.ticketservice.rules;

import org.kie.api.KieServices;
import org.kie.api.builder.KieBuilder;
import org.kie.api.builder.KieFileSystem;
import org.kie.api.builder.Message;
import org.kie.api.runtime.KieContainer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;

/**
 * Builds a Drools {@link KieContainer} from the .drl files under
 * src/main/resources/rules at application startup.
 *
 * The container is a singleton; a new lightweight KieSession is opened
 * per decision (see TicketDecisionService) so rule evaluation stays
 * stateless and thread-safe per request.
 */
@Configuration
public class DroolsConfig {

    private static final String RULES_PATH = "rules/";

    @Bean
    public KieContainer kieContainer() throws Exception {
        KieServices kieServices = KieServices.Factory.get();
        KieFileSystem kieFileSystem = kieServices.newKieFileSystem();

        // No custom kmodule.xml needed for a single default KieBase/KieSession,
        // so we skip writing one — avoids requiring drools-xml-support just to
        // marshal an empty KieModuleModel.
        PathMatchingResourcePatternResolver resolver = new PathMatchingResourcePatternResolver();
        Resource[] drlFiles = resolver.getResources("classpath*:" + RULES_PATH + "**/*.drl");

        if (drlFiles.length == 0) {
            throw new IllegalStateException(
                    "No Drools .drl files found under classpath:" + RULES_PATH
                            + " — ticket SLA/approval rules cannot be loaded.");
        }

        for (Resource drl : drlFiles) {
            String path = "src/main/resources/" + RULES_PATH + drl.getFilename();
            kieFileSystem.write(path, kieServices.getResources()
                    .newInputStreamResource(drl.getInputStream()));
        }

        KieBuilder kieBuilder = kieServices.newKieBuilder(kieFileSystem);
        kieBuilder.buildAll();

        if (kieBuilder.getResults().hasMessages(Message.Level.ERROR)) {
            throw new IllegalStateException(
                    "Drools rule compilation failed: " + kieBuilder.getResults().getMessages());
        }

        return kieServices.newKieContainer(kieServices.getRepository().getDefaultReleaseId());
    }
}
