package com.relevantz.ticketservice.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.relevantz.ticketservice.dto.FeedbackTemplateDtos.*;
import com.relevantz.ticketservice.exception.ResourceNotFoundException;
import com.relevantz.ticketservice.model.FeedbackTemplate;
import com.relevantz.ticketservice.repository.FeedbackTemplateRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;

/**
 * Manages ITSM-Manager-created feedback form templates linked to the service catalog.
 * Templates are matched to closed tickets by type → category → subcategory specificity.
 */
@Service
@Transactional
public class FeedbackTemplateService {

    private final FeedbackTemplateRepository templateRepository;
    private final ObjectMapper objectMapper;

    public FeedbackTemplateService(FeedbackTemplateRepository templateRepository,
                                   ObjectMapper objectMapper) {
        this.templateRepository = templateRepository;
        this.objectMapper = objectMapper;
    }

    // ── CRUD ──────────────────────────────────────────────────────────────────

    /** List all templates (active and inactive) for the ITSM Manager console */
    public List<FeedbackTemplateResponse> getAllTemplates() {
        return templateRepository.findAll().stream()
                .map(this::toResponse)
                .collect(Collectors.toList());
    }

    /** Get single template by ID */
    public FeedbackTemplateResponse getTemplate(Long id) {
        FeedbackTemplate t = findOrThrow(id);
        return toResponse(t);
    }

    /** Create a new feedback template */
    public FeedbackTemplateResponse createTemplate(FeedbackTemplateRequest req) {
        FeedbackTemplate t = new FeedbackTemplate();
        applyRequest(t, req);
        return toResponse(templateRepository.save(t));
    }

    /** Update an existing template */
    public FeedbackTemplateResponse updateTemplate(Long id, FeedbackTemplateRequest req) {
        FeedbackTemplate t = findOrThrow(id);
        applyRequest(t, req);
        return toResponse(templateRepository.save(t));
    }

    /** Toggle active/inactive status */
    public FeedbackTemplateResponse toggleActive(Long id, Boolean active) {
        FeedbackTemplate t = findOrThrow(id);
        t.setActive(active);
        return toResponse(templateRepository.save(t));
    }

    /** Delete a template */
    public void deleteTemplate(Long id) {
        findOrThrow(id);
        templateRepository.deleteById(id);
    }

    // ── Best-Match Resolution (called by CsatService when ticket is closed) ──

    /**
     * Finds the best-matching active template for the given ticket's service catalog values.
     * Returns the most specific match (subcategory > category > type > global).
     * Returns empty if no matching template exists.
     */
    public Optional<FeedbackTemplateResponse> findBestMatchTemplate(
            Long typeId, Long categoryId, Long subcategoryId) {

        List<FeedbackTemplate> candidates =
                templateRepository.findBestMatch(typeId, categoryId, subcategoryId);

        if (candidates.isEmpty()) return Optional.empty();

        // The query already orders by specificity DESC — first result is best match
        return Optional.of(toResponse(candidates.get(0)));
    }

    // ── Private Helpers ───────────────────────────────────────────────────────

    private void applyRequest(FeedbackTemplate t, FeedbackTemplateRequest req) {
        t.setTemplateName(req.getTemplateName());
        t.setServiceTypeId(req.getServiceTypeId());
        t.setServiceTypeName(req.getServiceTypeName());
        t.setCategoryId(req.getCategoryId());
        t.setCategoryName(req.getCategoryName());
        t.setSubcategoryId(req.getSubcategoryId());
        t.setSubcategoryName(req.getSubcategoryName());
        t.setActive(req.getActive() != null ? req.getActive() : true);
        t.setQuestionsJson(serializeQuestions(req.getQuestions()));
    }

    private FeedbackTemplateResponse toResponse(FeedbackTemplate t) {
        List<QuestionDto> questions = deserializeQuestions(t.getQuestionsJson());
        return FeedbackTemplateResponse.from(t, questions);
    }

    private String serializeQuestions(List<QuestionDto> questions) {
        if (questions == null || questions.isEmpty()) return "[]";
        try {
            return objectMapper.writeValueAsString(questions);
        } catch (JsonProcessingException e) {
            return "[]";
        }
    }

    private List<QuestionDto> deserializeQuestions(String json) {
        if (json == null || json.isBlank()) return new ArrayList<>();
        try {
            return objectMapper.readValue(json, new TypeReference<List<QuestionDto>>() {});
        } catch (JsonProcessingException e) {
            return new ArrayList<>();
        }
    }

    private FeedbackTemplate findOrThrow(Long id) {
        return templateRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Feedback template not found: " + id));
    }
}
