package com.serviceeverz.userservice.workflow.support;

import org.springframework.context.ApplicationContext;
import org.springframework.context.ApplicationContextAware;
import org.springframework.stereotype.Component;

/**
 * jBPM's BPMN2 script tasks execute plain Java snippets that are compiled
 * and run directly by the process engine — they are NOT Spring beans and
 * cannot have dependencies injected into them. This holder exposes the
 * running Spring {@link ApplicationContext} statically so that a script
 * task body can look up an existing, fully-wired Spring bean (e.g. a
 * task handler in {@code workflow.tasks}) and delegate to it.
 *
 * This class is purely additive infrastructure for the new jBPM
 * orchestration layer and does not alter any existing bean, flow, or
 * variable in the application.
 */
@Component
public class WorkflowSpringContext implements ApplicationContextAware {

    private static volatile ApplicationContext context;

    @Override
    public void setApplicationContext(ApplicationContext applicationContext) {
        WorkflowSpringContext.context = applicationContext;
    }

    public static <T> T getBean(Class<T> beanClass) {
        ApplicationContext ctx = context;
        if (ctx == null) {
            throw new IllegalStateException(
                    "Spring ApplicationContext is not yet available to the jBPM workflow engine");
        }
        return ctx.getBean(beanClass);
    }
}
