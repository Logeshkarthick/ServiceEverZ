package com.rvz.slaservice.scheduler;

import com.rvz.slaservice.client.MailClient;
import com.rvz.slaservice.client.TicketEscalationClient;
import com.rvz.slaservice.config.SlaConstants;
import com.rvz.slaservice.dto.request.EmailRequest;
import com.rvz.slaservice.entity.TicketSla;
import com.rvz.slaservice.repository.TicketSlaRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Pure-Java, poll-based replacement for the jBPM timer + boundary events
 * that used to sit on TicketSlaTracking ("fire notifications or escalate
 * ownership when response/resolution SLA thresholds approach or breach").
 *
 * There are two "timers":
 *  1. Warning timer  — fires once, when a RUNNING SLA has consumed
 *     {@code sla.escalation.warning-threshold-percent}% of its allotted
 *     time and is not yet breached.
 *  2. Breach/escalation timer — fires when a RUNNING SLA's dueAt has
 *     passed (marks it BREACHED, mirrors {@link com.rvz.slaservice.service.SlaService#checkBreach}),
 *     then re-fires every {@code sla.escalation.repeat-interval-minutes}
 *     while still breached, incrementing escalationLevel up to
 *     {@code sla.escalation.max-level}, each time sending a notification
 *     and — only if an escalation owner id is configured — reassigning
 *     ticket ownership via ticket-service.
 *
 * All existing SlaServiceImpl methods (startSla/putOnHold/releaseOnHold/
 * completeSla/checkBreach) are completely unchanged; this scheduler only
 * adds proactive, timer-driven behaviour on top of them.
 */
@Component
public class SlaEscalationScheduler {

    private static final Logger log = LoggerFactory.getLogger(SlaEscalationScheduler.class);

    private final TicketSlaRepository ticketSlaRepository;
    private final MailClient mailClient;
    private final TicketEscalationClient ticketEscalationClient;

    @Value("${itsm.manager.email}")
    private String itsmManagerEmail;

    @Value("${sla.escalation.warning-threshold-percent:80}")
    private int warningThresholdPercent;

    @Value("${sla.escalation.repeat-interval-minutes:30}")
    private long repeatIntervalMinutes;

    @Value("${sla.escalation.max-level:3}")
    private int maxEscalationLevel;

    @Value("${sla.escalation.owner-id:}")
    private String escalationOwnerId; // blank = ownership reassignment disabled (safe default)

    @Value("${sla.escalation.owner-name:SLA Escalation Owner}")
    private String escalationOwnerName;

    public SlaEscalationScheduler(TicketSlaRepository ticketSlaRepository,
                                   MailClient mailClient,
                                   TicketEscalationClient ticketEscalationClient) {
        this.ticketSlaRepository = ticketSlaRepository;
        this.mailClient = mailClient;
        this.ticketEscalationClient = ticketEscalationClient;
    }

    /**
     * Runs every 60 seconds — plays the role of jBPM's timer boundary
     * events, but as an explicit poll instead of an engine-managed timer.
     */
    @Scheduled(fixedDelay = 60_000)
    @Transactional
    public void monitorSlas() {
        fireApproachingWarnings();
        fireBreachTimers();
        fireRepeatEscalations();
    }

    // ── Threshold-approach warning (jBPM timer boundary event #1) ──────────

    private void fireApproachingWarnings() {
        LocalDateTime now = LocalDateTime.now();
        // An SLA is "approaching" once elapsed% >= warningThresholdPercent of the total window.
        // We can't express a percentage directly in a repository query, so we
        // pull all RUNNING+unwarned SLAs whose due date is still in the future
        // and filter in-memory (this table is small/bounded by open tickets).
        List<TicketSla> candidates = ticketSlaRepository
                .findByStatusAndDueAtBeforeAndWarningNotifiedAtIsNull(SlaConstants.STATUS_RUNNING, now.plusYears(10));

        for (TicketSla sla : candidates) {
            if (sla.getDueAt() == null || sla.getStartedAt() == null || sla.getDueAt().isBefore(now)) {
                continue; // already breached — handled by fireBreachTimers()
            }
            long totalMinutes = Duration.between(sla.getStartedAt(), sla.getDueAt()).toMinutes();
            long elapsedMinutes = Duration.between(sla.getStartedAt(), now).toMinutes();
            if (totalMinutes <= 0) continue;
            int elapsedPercent = (int) ((elapsedMinutes * 100) / totalMinutes);

            if (elapsedPercent >= warningThresholdPercent) {
                try {
                    sendWarningNotification(sla, elapsedPercent);
                    sla.setWarningNotifiedAt(now);
                    ticketSlaRepository.save(sla);
                } catch (Exception ex) {
                    log.error("[SlaEscalationScheduler] Failed to send warning for ticketId={}: {}",
                            sla.getTicketId(), ex.getMessage(), ex);
                }
            }
        }
    }

    // ── Breach timer (jBPM timer boundary event #2) ────────────────────────

    private void fireBreachTimers() {
        LocalDateTime now = LocalDateTime.now();
        List<TicketSla> overdue = ticketSlaRepository
                .findByStatusAndDueAtBefore(SlaConstants.STATUS_RUNNING, now);

        for (TicketSla sla : overdue) {
            try {
                sla.setBreached(true);
                sla.setStatus(SlaConstants.STATUS_BREACHED);
                sla.setEscalatedAt(now);
                sla.setEscalationLevel(1);
                ticketSlaRepository.save(sla);

                sendBreachNotification(sla, 1);
                escalateOwnershipIfConfigured(sla);

                log.info("[SlaEscalationScheduler] SLA breached for ticketId={} — escalation level 1", sla.getTicketId());
            } catch (Exception ex) {
                log.error("[SlaEscalationScheduler] Failed to process breach for ticketId={}: {}",
                        sla.getTicketId(), ex.getMessage(), ex);
            }
        }
    }

    // ── Repeated escalation while still breached ────────────────────────────

    private void fireRepeatEscalations() {
        LocalDateTime cutoff = LocalDateTime.now().minusMinutes(repeatIntervalMinutes);
        List<TicketSla> stillBreached = ticketSlaRepository
                .findByStatusAndEscalatedAtBefore(SlaConstants.STATUS_BREACHED, cutoff);

        for (TicketSla sla : stillBreached) {
            int currentLevel = sla.getEscalationLevel() == null ? 1 : sla.getEscalationLevel();
            if (currentLevel >= maxEscalationLevel) {
                continue; // already at the top of the escalation chain
            }
            try {
                int nextLevel = currentLevel + 1;
                sla.setEscalationLevel(nextLevel);
                sla.setEscalatedAt(LocalDateTime.now());
                ticketSlaRepository.save(sla);

                sendBreachNotification(sla, nextLevel);
                escalateOwnershipIfConfigured(sla);

                log.info("[SlaEscalationScheduler] Re-escalated ticketId={} to level {}", sla.getTicketId(), nextLevel);
            } catch (Exception ex) {
                log.error("[SlaEscalationScheduler] Failed to re-escalate ticketId={}: {}",
                        sla.getTicketId(), ex.getMessage(), ex);
            }
        }
    }

    // ── Notifications ───────────────────────────────────────────────────────

    private void sendWarningNotification(TicketSla sla, int elapsedPercent) {
        String subject = "SLA Warning - Ticket #" + sla.getTicketId();
        String body = "Ticket #" + sla.getTicketId() + " has consumed " + elapsedPercent
                + "% of its SLA window. Due at: " + sla.getDueAt() + ". Please take action before it breaches.";
        sendEmailSafe(itsmManagerEmail, subject, body);
    }

    private void sendBreachNotification(TicketSla sla, int level) {
        String subject = "SLA " + (level == 1 ? "BREACHED" : "ESCALATED (Level " + level + ")")
                + " - Ticket #" + sla.getTicketId();
        String body = "Ticket #" + sla.getTicketId() + " has breached its SLA (due at " + sla.getDueAt()
                + "). Escalation level: " + level + ". Immediate attention required.";
        sendEmailSafe(itsmManagerEmail, subject, body);
    }

    private void sendEmailSafe(String to, String subject, String body) {
        try {
            mailClient.sendEmail(new EmailRequest(to, subject, body, false));
        } catch (Exception ex) {
            log.warn("[SlaEscalationScheduler] Email dispatch failed: {}", ex.getMessage());
        }
    }

    // ── Ownership escalation (optional, config-gated, off by default) ──────

    private void escalateOwnershipIfConfigured(TicketSla sla) {
        if (escalationOwnerId == null || escalationOwnerId.isBlank()) {
            return; // ownership reassignment disabled — notifications only
        }
        try {
            Map<String, Object> body = new HashMap<>();
            body.put("assigneeId", Long.valueOf(escalationOwnerId.trim()));
            body.put("assigneeName", escalationOwnerName);
            body.put("assignedByName", "SLA Escalation Engine");
            body.put("isManual", true);
            ticketEscalationClient.assignTicket(sla.getTicketId(), body);
            log.info("[SlaEscalationScheduler] Ownership escalated for ticketId={} to ownerId={}",
                    sla.getTicketId(), escalationOwnerId);
        } catch (Exception ex) {
            log.warn("[SlaEscalationScheduler] Ownership escalation call failed for ticketId={}: {}",
                    sla.getTicketId(), ex.getMessage());
        }
    }
}
