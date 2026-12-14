package com.relevantz.ticketservice.scheduler;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import com.relevantz.ticketservice.service.AckEmailPollService;

/** Polls the shared Gmail inbox every 30 seconds for "Acknowledge" reply emails. */
@Component
public class AckEmailPollingScheduler {

    private static final Logger log = LoggerFactory.getLogger(AckEmailPollingScheduler.class);
    private final AckEmailPollService pollService;

    public AckEmailPollingScheduler(AckEmailPollService pollService) {
        this.pollService = pollService;
    }

    @Scheduled(fixedDelayString = "${email.imap.ack-poll-interval-ms:30000}", initialDelay = 10000)
    public void poll() {
        try {
            pollService.pollForAcknowledgements();
        } catch (Exception ex) {
            log.error("Ack scheduler poll error: {}", ex.getMessage(), ex);
        }
    }
}
