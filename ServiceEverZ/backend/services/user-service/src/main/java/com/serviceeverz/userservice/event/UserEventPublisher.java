package com.serviceeverz.userservice.event;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;

import com.serviceeverz.userservice.usermanagement.entity.User;

/**
 * Publishes user-lifecycle events to Kafka. Publish failures never block the
 * caller's transaction -- the user record is the source of truth, and event
 * delivery is best-effort/asynchronous.
 */
@Component
public class UserEventPublisher {

    private final KafkaTemplate<String, Object> kafkaTemplate;
    private final String userCreatedTopic;

    public UserEventPublisher(
            KafkaTemplate<String, Object> kafkaTemplate,
            @Value("${app.kafka.topic.user-created}") String userCreatedTopic
    ) {
        this.kafkaTemplate = kafkaTemplate;
        this.userCreatedTopic = userCreatedTopic;
    }

    public void publishUserCreated(User user) {
        try {
            UserCreatedEvent event = new UserCreatedEvent(
                    user.getId(),
                    user.getEmployeeId(),
                    user.getFirstName(),
                    user.getLastName(),
                    user.getEmail(),
                    user.getDepartment() != null ? user.getDepartment().getId() : null,
                    user.getDepartment() != null ? user.getDepartment().getName() : null,
                    user.getDesignation() != null ? user.getDesignation().getId() : null,
                    user.getDesignation() != null ? user.getDesignation().getName() : null,
                    user.getStatus() != null ? user.getStatus().name() : null,
                    user.getCreatedBy(),
                    user.getCreatedAt()
            );

            // Key by userId so all events for the same user land on the same partition/order.
            String key = user.getId() != null ? String.valueOf(user.getId()) : user.getEmail();
            kafkaTemplate.send(userCreatedTopic, key, event);
        } catch (Exception e) {
            // Do not fail user creation just because event publishing failed.
            System.err.println("Failed to publish USER_CREATED event for userId="
                    + user.getId() + ": " + e.getMessage());
        }
    }
}
