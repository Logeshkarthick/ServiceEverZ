package com.rvz.slaservice.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.SchedulingConfigurer;
import org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler;
import org.springframework.scheduling.config.ScheduledTaskRegistrar;

/**
 * Enables Spring scheduling and gives the SLA monitoring/escalation
 * scheduler its own thread pool, following the same pattern already used
 * by action-service's AutoCloseSchedulerConfig.
 *
 * This scheduler is the rule-based replacement for the jBPM timer +
 * boundary-event mechanics that used to sit on TicketSlaTracking.
 */
@Configuration
@EnableScheduling
public class SlaSchedulerConfig implements SchedulingConfigurer {

    @Override
    public void configureTasks(ScheduledTaskRegistrar registrar) {
        ThreadPoolTaskScheduler scheduler = new ThreadPoolTaskScheduler();
        scheduler.setPoolSize(2);
        scheduler.setThreadNamePrefix("sla-escalation-");
        scheduler.setWaitForTasksToCompleteOnShutdown(true);
        scheduler.setAwaitTerminationSeconds(30);
        scheduler.initialize();
        registrar.setTaskScheduler(scheduler);
    }
}
