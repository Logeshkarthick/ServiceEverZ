package com.rvz.slaservice.client;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;

import java.util.Map;

/**
 * Feign client used only for the OPTIONAL "escalate ownership" step of SLA
 * breach handling (see SlaEscalationScheduler). Reuses ticket-service's
 * existing PUT /api/tickets/{id}/assign endpoint — no ticket-service change
 * required. Disabled by default via sla.escalation.owner-id (see
 * application.properties); if left unset the scheduler never calls this,
 * so ticket-service behaviour is completely unaffected unless an operator
 * explicitly configures an escalation owner.
 */
@FeignClient(name = "ticket-service", url = "${ticket.service.url}")
public interface TicketEscalationClient {

    @PutMapping("/{id}/assign")
    Object assignTicket(@PathVariable("id") Long ticketId, @RequestBody Map<String, Object> body);
}
