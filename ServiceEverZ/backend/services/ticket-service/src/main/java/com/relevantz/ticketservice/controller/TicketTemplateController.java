package com.relevantz.ticketservice.controller;
 
import java.util.List;
import java.util.stream.Collectors;
 
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
 
import com.relevantz.ticketservice.dto.ApiResponse;
import com.relevantz.ticketservice.dto.SaveTemplateRequest;
import com.relevantz.ticketservice.dto.TemplateResponse;
import com.relevantz.ticketservice.model.TicketTemplate;
import com.relevantz.ticketservice.service.TicketTemplateService;
 
/**
 * US-154: Ticket templates.
 * New, additive-only endpoints — does not touch any existing ticket-service
 * endpoint or contract other teams depend on.
 */
@RestController
@RequestMapping(value = "/api/tickets/templates", produces = "application/json")
public class TicketTemplateController {
 
    private final TicketTemplateService service;
 
    public TicketTemplateController(TicketTemplateService service) {
        this.service = service;
    }
 
    // POST /api/tickets/templates — "Save as Template"
    @PostMapping
    public ResponseEntity<ApiResponse<TemplateResponse>> save(@RequestBody SaveTemplateRequest req) {
        ApiResponse<TemplateResponse> resp = new ApiResponse<>();
        try {
            TicketTemplate saved = service.save(req);
            resp.setSuccess(true);
            resp.setMessage("Template saved");
            resp.setData(TemplateResponse.from(saved));
            return ResponseEntity.ok(resp);
        } catch (IllegalArgumentException ex) {
            resp.setSuccess(false);
            resp.setMessage(ex.getMessage());
            return ResponseEntity.badRequest().body(resp);
        }
    }
 
    // GET /api/tickets/templates?requesterId=X — populates the "Select Template" dropdown
    // Only ever returns templates owned by requesterId — never other users' templates.
    @GetMapping
    public ResponseEntity<ApiResponse<List<TemplateResponse>>> listMine(@RequestParam Long requesterId) {
        List<TemplateResponse> list = service.listForRequester(requesterId).stream()
                .map(TemplateResponse::from)
                .collect(Collectors.toList());
        ApiResponse<List<TemplateResponse>> resp = new ApiResponse<>();
        resp.setSuccess(true);
        resp.setData(list);
        return ResponseEntity.ok(resp);
    }
 
    // DELETE /api/tickets/templates/{id}?requesterId=X
    @DeleteMapping("/{id}")
    public ResponseEntity<ApiResponse<Void>> delete(@PathVariable("id") Long templateId,
                                                      @RequestParam Long requesterId) {
        boolean deleted = service.delete(templateId, requesterId);
        ApiResponse<Void> resp = new ApiResponse<>();
        if (!deleted) {
            resp.setSuccess(false);
            resp.setMessage("Template not found");
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body(resp);
        }
        resp.setSuccess(true);
        resp.setMessage("Template deleted");
        return ResponseEntity.ok(resp);
    }
}
 