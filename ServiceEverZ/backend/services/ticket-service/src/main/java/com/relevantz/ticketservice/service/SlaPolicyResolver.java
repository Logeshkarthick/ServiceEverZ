package com.relevantz.ticketservice.service;

import com.relevantz.ticketservice.client.UserServiceClient;
import com.relevantz.ticketservice.model.Priority;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.Map;

/**
 * Single source of truth for "how long does a ticket of priority X get to be
 * resolved?" — it reads the SLA Management Policy that the ITSM Manager
 * configured on the SLA Management screen (user-service /api/v1/admin/sla/policies).
 *
 * BUG FIX (SLA countdown showed the wrong time): ticket deadlines used to be
 * derived from hard-coded hours (Drools rules / application properties:
 * HIGH=8h, MEDIUM=24h, LOW=72h) so e.g. a LOW policy of 4 hours still counted
 * down from 72 hours. Every place that stamps an SLA deadline now goes through
 * this class, so "LOW = 4 hours" means the countdown starts at exactly 4:00:00.
 */
@Component
public class SlaPolicyResolver {

    private static final Logger log = LoggerFactory.getLogger(SlaPolicyResolver.class);

    private final UserServiceClient userServiceClient;

    public SlaPolicyResolver(UserServiceClient userServiceClient) {
        this.userServiceClient = userServiceClient;
    }

    /**
     * Resolution time in minutes for the given priority, taken from the active
     * SLA policy. Falls back to {@code fallbackMinutes} only if the policy
     * service can't be reached / has no active policy (logged as a warning).
     */
    public long resolutionMinutes(Priority priority, long fallbackMinutes) {
        if (priority == null) return fallbackMinutes;
        try {
            Map<String, Object> policy = userServiceClient.getSlaPolicyByPriority(priority.name());
            if (policy != null) {
                Object active = policy.get("active");
                if (active == null || Boolean.TRUE.equals(active)) {
                    Long minutes = asLong(policy.get("resolutionTimeMinutes"));
                    if (minutes != null && minutes > 0) return minutes;
                    Object hours = policy.get("resolutionTimeHours");
                    if (hours instanceof Number n && n.doubleValue() > 0) {
                        return Math.round(n.doubleValue() * 60);
                    }
                }
            }
            log.warn("No active SLA policy returned for priority {} — using fallback of {} minutes.",
                    priority, fallbackMinutes);
        } catch (Exception e) {
            log.warn("Could not fetch SLA policy for priority {} — using fallback of {} minutes. Reason: {}",
                    priority, fallbackMinutes, e.getMessage());
        }
        return fallbackMinutes;
    }

    /** Deadline = start + the configured resolution time for this priority. */
    public LocalDateTime deadlineFor(LocalDateTime start, Priority priority, long fallbackMinutes) {
        return start.plusMinutes(resolutionMinutes(priority, fallbackMinutes));
    }

    private static Long asLong(Object o) {
        if (o instanceof Number n) return n.longValue();
        if (o instanceof String s && !s.isBlank()) {
            try { return Long.parseLong(s.trim()); } catch (NumberFormatException ignored) { }
        }
        return null;
    }
}
