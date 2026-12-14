package com.serviceeverz.emailservice.kafka;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

import com.serviceeverz.emailservice.event.EmailEvent;
import com.serviceeverz.emailservice.service.EmailService;

/**
 * Listens on the email-automation topic and hands each event to
 * {@link EmailService}.
 * <p>
 * Dedup note: this uses a small in-memory, best-effort LRU of recently-seen
 * eventIds to avoid double-sending on redelivery (e.g. after a consumer
 * rebalance). It is NOT durable across restarts or shared across multiple
 * email-service instances — for that, back this with a persistent store
 * (e.g. a "processed_email_event" table) keyed on eventId.
 */
@Component
public class EmailEventListener {

    private static final Logger log = LoggerFactory.getLogger(EmailEventListener.class);
    private static final int DEDUP_CAPACITY = 5000;

    private final EmailService emailService;

    // Bounded LRU set (via LinkedHashMap in access-order eviction mode)
    private final Map<String, Boolean> recentlyProcessed = Collections
            .synchronizedMap(new LinkedHashMap<>(DEDUP_CAPACITY, 0.75f, false) {
                @Override
                protected boolean removeEldestEntry(Map.Entry<String, Boolean> eldest) {
                    return size() > DEDUP_CAPACITY;
                }
            });

    public EmailEventListener(EmailService emailService) {
        this.emailService = emailService;
    }

    @KafkaListener(topics = "${email.events.topic}", groupId = "${email.events.consumer-group}",
            containerFactory = "emailEventKafkaListenerContainerFactory")
    public void onEmailEvent(EmailEvent event) {
        if (event == null || event.getTo() == null || event.getTo().isBlank()) {
            log.warn("Discarding email event with no recipient: {}", event);
            return;
        }

        String eventId = event.getEventId();
        if (eventId != null && recentlyProcessed.putIfAbsent(eventId, Boolean.TRUE) != null) {
            log.info("Duplicate email event {} (eventId={}) — skipping resend", event.getEventType(), eventId);
            return;
        }

        log.info("Processing email event {} (eventId={}) for ticket {} -> {}", event.getEventType(), eventId,
                event.getTicketNumber() != null ? event.getTicketNumber() : event.getTicketId(), event.getTo());

        // Let a genuine send failure propagate — the Kafka error handler will
        // retry a few times, then route the message to the dead-letter topic
        // instead of losing it silently.
        emailService.sendEventEmail(event);
    }
}
