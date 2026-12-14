package com.relevantz.ticketservice.kafka;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Service;

import com.relevantz.ticketservice.event.EmailEvent;
import com.relevantz.ticketservice.event.EmailEventType;

/**
 * Publishes email-automation events for ticket-service.
 * <p>
 * This replaces the old synchronous {@code MailClient} Feign call to
 * mail-service. Publishing is fire-and-forget from the caller's perspective —
 * a Kafka outage must never roll back a ticket transaction, so failures are
 * only logged, exactly like the old {@code sendEmail}/{@code sendHtmlEmail}
 * helpers already did for Feign failures.
 */
@Service
public class EmailEventProducer {

    private static final Logger log = LoggerFactory.getLogger(EmailEventProducer.class);
    private static final String SOURCE_SERVICE = "ticket-service";

    private final KafkaTemplate<String, EmailEvent> kafkaTemplate;

    @Value("${email.events.topic}")
    private String emailEventsTopic;

    public EmailEventProducer(KafkaTemplate<String, EmailEvent> kafkaTemplate) {
        this.kafkaTemplate = kafkaTemplate;
    }

    public void publish(EmailEventType eventType, String to, String subject, String body, boolean htmlBody,
            Long ticketId, String ticketNumber) {
        if (to == null || to.isBlank()) {
            log.warn("Skipping email event {} — recipient is blank. Subject: {}", eventType, subject);
            return;
        }
        EmailEvent event = new EmailEvent(eventType, to, subject, body, htmlBody, ticketId, ticketNumber,
                SOURCE_SERVICE);
        // Key by ticketNumber (falls back to ticketId) so all emails for the same
        // ticket land on the same partition and are delivered in order.
        String key = ticketNumber != null ? ticketNumber : (ticketId != null ? String.valueOf(ticketId) : to);
        try {
            kafkaTemplate.send(emailEventsTopic, key, event).whenComplete((result, ex) -> {
                if (ex != null) {
                    log.warn("Failed to publish email event {} to {}: {}", eventType, to, ex.getMessage());
                } else {
                    log.debug("Published email event {} (eventId={}) to {}", eventType, event.getEventId(), to);
                }
            });
        } catch (Exception ex) {
            log.warn("Failed to publish email event {} to {}: {}", eventType, to, ex.getMessage());
        }
    }
}
