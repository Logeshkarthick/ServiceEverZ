package com.serviceeverz.roleservice.event;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.serviceeverz.roleservice.entity.Role;
import com.serviceeverz.roleservice.mapping.entity.UserRoleMapping;
import com.serviceeverz.roleservice.mapping.repository.UserRoleMappingRepository;
import com.serviceeverz.roleservice.role.repository.RoleRepository;

/**
 * Consumes USER_CREATED events published by user-service and initializes the
 * new user's default role/access so they have baseline permissions from the
 * moment their account exists.
 */
@Component
public class UserCreatedEventListener {

    private static final Logger log = LoggerFactory.getLogger(UserCreatedEventListener.class);

    private final RoleRepository roleRepository;
    private final UserRoleMappingRepository mappingRepository;
    private final String defaultRoleName;

    public UserCreatedEventListener(
            RoleRepository roleRepository,
            UserRoleMappingRepository mappingRepository,
            @Value("${app.role.default-role-name:END_USER}") String defaultRoleName
    ) {
        this.roleRepository = roleRepository;
        this.mappingRepository = mappingRepository;
        this.defaultRoleName = defaultRoleName;
    }

    @KafkaListener(
            topics = "${app.kafka.topic.user-created}",
            groupId = "${spring.kafka.consumer.group-id}",
            containerFactory = "kafkaListenerContainerFactory"
    )
    @Transactional
    public void onUserCreated(UserCreatedEvent event) {
        if (event == null || event.getUserId() == null) {
            log.warn("Received USER_CREATED event with no userId, ignoring: {}", event);
            return;
        }

        Role defaultRole = roleRepository.findByNameIgnoreCase(defaultRoleName).orElse(null);
        if (defaultRole == null) {
            log.warn("Default role '{}' not found, cannot initialize access for userId={}",
                    defaultRoleName, event.getUserId());
            return;
        }

        boolean alreadyAssigned = mappingRepository
                .existsByUserIdAndRoleIdAndActiveTrue(event.getUserId(), defaultRole.getId());

        if (alreadyAssigned) {
            log.info("userId={} already has role '{}', skipping (likely a duplicate/replayed event)",
                    event.getUserId(), defaultRoleName);
            return;
        }

        Long assignedBy = event.getCreatedBy() != null ? event.getCreatedBy() : 0L;
        mappingRepository.save(new UserRoleMapping(event.getUserId(), defaultRole, assignedBy));

        log.info("Initialized default role '{}' for new userId={} (email={})",
                defaultRoleName, event.getUserId(), event.getEmail());
    }
}
