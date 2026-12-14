package com.rvz.serviceeverz.service;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import com.rvz.serviceeverz.entity.ChangePlan;
import com.rvz.serviceeverz.enums.ChangeStatus;
import com.rvz.serviceeverz.repository.ChangePlanRepository;

/**
 * Sends ONE reminder e-mail to all users shortly before an APPROVED change plan starts.
 *
 * Only plans that the ITSM manager has approved (status APPROVED) get a reminder:
 * drafts, pending, rejected, cancelled and freeze-conflict plans never do.
 */
@Component
public class ChangeReminderScheduler {

    private static final Logger log = LoggerFactory.getLogger(ChangeReminderScheduler.class);

    private final ChangePlanRepository changePlanRepository;
    private final EmailComposerService emailComposerService;
    private final UserLookupService userLookupService;

    /** How long before the planned start the reminder goes out (default 60 minutes). */
    @Value("${change.reminder.lead-minutes:60}")
    private long leadMinutes;

    public ChangeReminderScheduler(ChangePlanRepository changePlanRepository,
                                   EmailComposerService emailComposerService,
                                   UserLookupService userLookupService) {
        this.changePlanRepository = changePlanRepository;
        this.emailComposerService = emailComposerService;
        this.userLookupService = userLookupService;
    }

    @Scheduled(fixedDelay = 60_000, initialDelay = 30_000)
    public void sendDueReminders() {
        try {
            LocalDateTime now = LocalDateTime.now();
            List<ChangePlan> approved = changePlanRepository.findAllByStatus(ChangeStatus.APPROVED);
            for (ChangePlan plan : approved) {
                if (Boolean.TRUE.equals(plan.getReminderSent()) || plan.getPlannedStartTime() == null) {
                    continue;
                }
                LocalDateTime start = plan.getPlannedStartTime();
                if (!start.isAfter(now)) {
                    continue; // already started / missed - nothing to remind about
                }
                if (start.isAfter(now.plusMinutes(leadMinutes))) {
                    continue; // not due yet
                }
                // Approved after the reminder window had already begun: the approval mail was
                // the heads-up, so don't send a second mail within minutes of it.
                boolean approvedInsideWindow = plan.getDecisionAt() != null
                        && plan.getDecisionAt().isAfter(start.minusMinutes(leadMinutes));
                if (!approvedInsideWindow) {
                    long minutesLeft = Duration.between(now, start).toMinutes();
                    emailComposerService.sendMaintenanceReminderToAllUsers(
                            userLookupService.allUserEmails(), plan, minutesLeft);
                    log.info("Reminder sent for {} (starts in {} min)", plan.getChangeNumber(), minutesLeft);
                }
                plan.setReminderSent(true);
                changePlanRepository.save(plan);
            }
        } catch (Exception ex) {
            log.warn("Reminder job failed: {}", ex.getMessage());
        }
    }
}
