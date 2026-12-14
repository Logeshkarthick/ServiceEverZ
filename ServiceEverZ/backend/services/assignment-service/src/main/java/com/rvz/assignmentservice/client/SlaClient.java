package com.rvz.assignmentservice.client;

import java.util.Map;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;

/**
 * Feign client for sla-service — used for use case #8 (SLA-aware
 * prioritization). GET /{ticketId} reads the running SLA clock;
 * POST /start starts one if none exists yet.
 */
@FeignClient(name = "sla-client", url = "${sla.service.url}")
public interface SlaClient {

    // GET /api/sla/{ticketId}
    @GetMapping("/{ticketId}")
    Map<String, Object> getSla(@PathVariable("ticketId") Long ticketId);

    // POST /api/sla/start   body: { "ticketId": ..., "slaMinutes": ... }
    @PostMapping("/start")
    Map<String, Object> startSla(@RequestBody Map<String, Object> body);
}
