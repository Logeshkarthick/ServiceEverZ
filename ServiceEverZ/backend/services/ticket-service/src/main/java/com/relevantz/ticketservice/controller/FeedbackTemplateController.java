package com.relevantz.ticketservice.controller;

import com.relevantz.ticketservice.dto.FeedbackTemplateDtos.*;
import com.relevantz.ticketservice.service.FeedbackTemplateService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * REST Controller — Feedback Template Management
 *
 * ITSM Manager endpoints (role: ITSM_MANAGER):
 *   GET    /api/feedback-templates          — list all templates
 *   GET    /api/feedback-templates/{id}     — get single template
 *   POST   /api/feedback-templates          — create template
 *   PUT    /api/feedback-templates/{id}     — update template
 *   PATCH  /api/feedback-templates/{id}/toggle-active?active=true|false
 *   DELETE /api/feedback-templates/{id}     — delete template
 *
 * Public endpoint (no auth):
 *   GET    /api/feedback-templates/resolve?typeId=&categoryId=&subcategoryId=
 *          — used by FeedbackFormPage to load the correct question set from token
 */
@RestController
@RequestMapping("/api/feedback-templates")
public class FeedbackTemplateController {

    private final FeedbackTemplateService templateService;

    public FeedbackTemplateController(FeedbackTemplateService templateService) {
        this.templateService = templateService;
    }

    /** List all templates */
    @GetMapping
    public ResponseEntity<List<FeedbackTemplateResponse>> getAllTemplates() {
        return ResponseEntity.ok(templateService.getAllTemplates());
    }

    /** Get single template */
    @GetMapping("/{id}")
    public ResponseEntity<FeedbackTemplateResponse> getTemplate(@PathVariable Long id) {
        return ResponseEntity.ok(templateService.getTemplate(id));
    }

    /**
     * Resolve best-match template for a closed ticket's catalog values.
     * Called publicly from the feedback form link (no auth needed).
     */
    @GetMapping("/resolve")
    public ResponseEntity<?> resolveBestMatch(
            @RequestParam(required = false) Long typeId,
            @RequestParam(required = false) Long categoryId,
            @RequestParam(required = false) Long subcategoryId) {

        return templateService.findBestMatchTemplate(typeId, categoryId, subcategoryId)
                .<ResponseEntity<?>>map(ResponseEntity::ok)
                .orElse(ResponseEntity.noContent().build());
    }

    /** Create template */
    @PostMapping
    public ResponseEntity<FeedbackTemplateResponse> createTemplate(
            @Valid @RequestBody FeedbackTemplateRequest req) {
        return ResponseEntity.ok(templateService.createTemplate(req));
    }

    /** Update template */
    @PutMapping("/{id}")
    public ResponseEntity<FeedbackTemplateResponse> updateTemplate(
            @PathVariable Long id,
            @Valid @RequestBody FeedbackTemplateRequest req) {
        return ResponseEntity.ok(templateService.updateTemplate(id, req));
    }

    /** Toggle active status */
    @PatchMapping("/{id}/toggle-active")
    public ResponseEntity<FeedbackTemplateResponse> toggleActive(
            @PathVariable Long id,
            @RequestParam Boolean active) {
        return ResponseEntity.ok(templateService.toggleActive(id, active));
    }

    /** Delete template */
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> deleteTemplate(@PathVariable Long id) {
        templateService.deleteTemplate(id);
        return ResponseEntity.noContent().build();
    }
}
