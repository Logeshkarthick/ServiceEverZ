package com.serviceeverz.emailservice.event;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

import com.serviceeverz.emailservice.service.EmailService;

/**
 * Consumes USER_CREATED events published by user-service and sends the new
 * user a welcome notification asynchronously (decoupled from the synchronous
 * temp-password email that user-service triggers directly).
 */
@Component
public class UserCreatedEventListener {

    private static final Logger log = LoggerFactory.getLogger(UserCreatedEventListener.class);

    private final EmailService emailService;

    public UserCreatedEventListener(EmailService emailService) {
        this.emailService = emailService;
    }

    @KafkaListener(
            topics = "${app.kafka.topic.user-created}",
            groupId = "${spring.kafka.consumer.group-id}",
            containerFactory = "kafkaListenerContainerFactory"
    )
    public void onUserCreated(UserCreatedEvent event) {
        if (event == null || event.getEmail() == null || event.getEmail().isBlank()) {
            log.warn("Received USER_CREATED event with no email, cannot send welcome notification: {}", event);
            return;
        }

        try {
            emailService.sendWelcomeEmail(
                    event.getEmail(),
                    event.getFirstName(),
                    event.getLastName(),
                    event.getDesignationName()
            );
            log.info("Sent welcome notification to {} (userId={})", event.getEmail(), event.getUserId());
        } catch (Exception e) {
            // Non-fatal: a failed welcome email should not cause the message to be redelivered forever.
            log.warn("Failed to send welcome notification to {}: {}", event.getEmail(), e.getMessage());
        }
    }
}
