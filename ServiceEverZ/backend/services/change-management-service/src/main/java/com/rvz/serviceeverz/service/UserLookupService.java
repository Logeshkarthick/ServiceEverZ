package com.rvz.serviceeverz.service;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import com.fasterxml.jackson.databind.JsonNode;
import com.rvz.serviceeverz.feign.UserServiceClient;

/**
 * Display-name and e-mail lookups against user-service. Tolerant of the different response
 * shapes (plain user/list, {"data": ...}, or a paged {"data": {"content": [...]}}), and never throws.
 */
@Service
public class UserLookupService {

    private static final Logger log = LoggerFactory.getLogger(UserLookupService.class);

    private final UserServiceClient userServiceClient;

    public UserLookupService(UserServiceClient userServiceClient) {
        this.userServiceClient = userServiceClient;
    }

    /** Display name of a user, or null if it cannot be resolved. */
    public String resolveName(Long userId) {
        if (userId == null) return null;
        try {
            JsonNode node = unwrap(userServiceClient.getUserNode(userId));
            if (node == null) return null;
            for (String f : new String[] {"fullName", "name", "username"}) {
                if (node.hasNonNull(f) && !node.get(f).asText().isBlank()) return node.get(f).asText();
            }
            String first = node.hasNonNull("firstName") ? node.get("firstName").asText() : "";
            String last  = node.hasNonNull("lastName")  ? node.get("lastName").asText()  : "";
            String full = (first + " " + last).trim();
            return full.isEmpty() ? null : full;
        } catch (Exception ex) {
            log.warn("Could not resolve name for user {}: {}", userId, ex.getMessage());
            return null;
        }
    }

    /** E-mail address of a user, or null if it cannot be resolved. */
    public String resolveEmail(Long userId) {
        if (userId == null) return null;
        try {
            JsonNode node = unwrap(userServiceClient.getUserNode(userId));
            if (node != null && node.hasNonNull("email") && !node.get("email").asText().isBlank()) {
                return node.get("email").asText().trim();
            }
            log.warn("User {} has no e-mail address in user-service", userId);
            return null;
        } catch (Exception ex) {
            log.warn("Could not resolve e-mail for user {}: {}", userId, ex.getMessage());
            return null;
        }
    }

    /** E-mail addresses of every user that has one (de-duplicated). Empty list on failure. */
    public List<String> allUserEmails() {
        try {
            JsonNode root = unwrap(userServiceClient.getAllUsersNode());
            JsonNode list = root;
            if (root != null && root.isObject()) {
                for (String f : new String[] {"content", "users", "items", "data"}) {
                    if (root.has(f) && root.get(f).isArray()) { list = root.get(f); break; }
                }
            }
            Set<String> emails = new LinkedHashSet<>();
            if (list != null && list.isArray()) {
                for (JsonNode u : list) {
                    if (u.hasNonNull("email") && !u.get("email").asText().isBlank()) {
                        emails.add(u.get("email").asText().trim());
                    }
                }
            }
            if (emails.isEmpty()) log.warn("User list returned no e-mail addresses");
            return new ArrayList<>(emails);
        } catch (Exception ex) {
            log.warn("Could not load user e-mail list: {}", ex.getMessage());
            return new ArrayList<>();
        }
    }

    private JsonNode unwrap(JsonNode node) {
        if (node != null && node.isObject() && node.has("data") && !node.get("data").isNull()) {
            return node.get("data");
        }
        return node;
    }
}
