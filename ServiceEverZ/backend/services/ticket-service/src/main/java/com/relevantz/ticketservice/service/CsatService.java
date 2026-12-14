package com.relevantz.ticketservice.service;

import com.relevantz.ticketservice.client.ServiceCatalogClient;
import com.relevantz.ticketservice.dto.CsatDtos.*;
import com.relevantz.ticketservice.dto.FeedbackTemplateDtos.FeedbackTemplateResponse;
import com.relevantz.ticketservice.model.CsatSurvey;
import com.relevantz.ticketservice.model.Ticket;
import com.relevantz.ticketservice.repository.CsatSurveyRepository;
import com.relevantz.ticketservice.repository.TicketRepository;
import com.relevantz.ticketservice.exception.ResourceNotFoundException;
import com.relevantz.ticketservice.exception.BadRequestException;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import jakarta.mail.internet.MimeMessage;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Sub-module 02 — CSAT / Feedback Service (Updated)
 *
 * Key changes from original:
 *  - triggerSurveyIfNeeded now resolves the best-matching FeedbackTemplate
 *    for the ticket's service type / category / subcategory combination.
 *  - The templateId is embedded in the survey token so the frontend can
 *    load the correct dynamic question set from /api/feedback-templates/resolve.
 *  - No predefined fixed questions — everything is driven by templates.
 */
@Service
@Transactional
public class CsatService {

    private final CsatSurveyRepository csatRepository;
    private final TicketRepository ticketRepository;
    private final FeedbackTemplateService templateService;
    private final JavaMailSender mailSender;
    private final ObjectMapper objectMapper;
    private final ServiceCatalogClient catalogClient;

    @Value("${spring.mail.username:servicedesk@company.com}")
    private String fromAddress;

    @Value("${app.frontend.url:http://localhost:5173}")
    private String frontendUrl;

    public CsatService(CsatSurveyRepository csatRepository,
                       TicketRepository ticketRepository,
                       FeedbackTemplateService templateService,
                       JavaMailSender mailSender,
                       ObjectMapper objectMapper,
                       ServiceCatalogClient catalogClient) {
        this.csatRepository   = csatRepository;
        this.ticketRepository = ticketRepository;
        this.templateService  = templateService;
        this.mailSender       = mailSender;
        this.objectMapper     = objectMapper;
        this.catalogClient    = catalogClient;
    }

    // ── Trigger Survey on Ticket Closed ──────────────────────────────────────

    /**
     * Called by TicketService when ticket status changes to CLOSED.
     * (Changed from RESOLVED/CLOSED — feedback is sent only on CLOSED per requirement.)
     * Idempotent — will NOT send a second email if one was already sent.
     *
     * Resolves the best-matching feedback template for the ticket's service catalog
     * combination and embeds the templateId in the survey link token.
     */
    public void triggerSurveyIfNeeded(Long ticketId, String requesterEmail) {

        Ticket ticket = ticketRepository.findById(ticketId)
                .orElseThrow(() -> new ResourceNotFoundException("Ticket not found: " + ticketId));

        // ── Duplicate prevention ──────────────────────────────────────────────
        Optional<CsatSurvey> existing = csatRepository.findByTicketId(ticketId);
        if (existing.isPresent() && Boolean.TRUE.equals(existing.get().getSurveySent())) {
            System.out.println("[CsatService] Survey already sent for ticket " + ticketId + " — skipping.");
            return;
        }

        // ── Make sure the ticket carries its catalog ids ──────────────────────
        // Tickets created from the UI never stored typeId, so a template tied to a
        // service type could never match ("No active feedback template found").
        resolveMissingCatalogIds(ticket);

        // ── Resolve best-matching template ────────────────────────────────────
        Optional<FeedbackTemplateResponse> templateOpt = templateService.findBestMatchTemplate(
                ticket.getTypeId(),
                ticket.getCategoryId(),
                ticket.getSubCategoryId());

        if (templateOpt.isEmpty()) {
            System.out.println("[CsatService] No active feedback template found for ticket "
                    + ticketId + " (typeId=" + ticket.getTypeId() + ", categoryId=" + ticket.getCategoryId()
                    + ", subCategoryId=" + ticket.getSubCategoryId() + ") — survey not sent.");
            return;
        }
        FeedbackTemplateResponse template = templateOpt.get();

        // Create or update the survey placeholder record
        CsatSurvey survey = existing.orElse(new CsatSurvey());
        survey.setTicketId(ticketId);
        survey.setTicketNumber(ticket.getTicketNumber());
        survey.setRequesterName(ticket.getRequesterName());
        survey.setRequesterUserId(ticket.getUserId());
        survey.setResolvedById(ticket.getAssigneeId());
        survey.setResolvedByName(ticket.getAssigneeName());
        survey.setCategoryName(ticket.getCategoryName());
        survey.setSurveySent(true);
        csatRepository.save(survey);

        // Build token with templateId included
        String token = buildSurveyToken(ticket, requesterEmail, template.getTemplateId());
        String surveyLink = frontendUrl + "/feedback?token=" + token;

        sendSurveyEmail(requesterEmail, ticket.getTicketNumber(), surveyLink,
                ticket.getRequesterName(), template.getTemplateName());
    }

    /**
     * Fills typeId / categoryId / subCategoryId on the ticket from the service catalog
     * (item -> sub-category -> category -> service type) when they are missing, and saves them.
     */
    @SuppressWarnings("unchecked")
    private void resolveMissingCatalogIds(Ticket ticket) {
        boolean changed = false;
        try {
            if ((ticket.getSubCategoryId() == null || ticket.getCategoryId() == null) && ticket.getItemId() != null) {
                Map<String, Object> item = catalogClient.getServiceById(ticket.getItemId());
                if (item != null) {
                    if (ticket.getSubCategoryId() == null && item.get("subcategoryId") instanceof Number n) {
                        ticket.setSubCategoryId(n.longValue());
                        changed = true;
                    }
                    if (ticket.getCategoryId() == null && item.get("categoryId") instanceof Number n) {
                        ticket.setCategoryId(n.longValue());
                        changed = true;
                    }
                }
            }
            if (ticket.getTypeId() == null && ticket.getCategoryId() != null) {
                Map<String, Object> cat = catalogClient.getCategoryById(ticket.getCategoryId());
                if (cat != null && cat.get("serviceTypeId") instanceof Number n) {
                    ticket.setTypeId(n.longValue());
                    changed = true;
                }
            }
        } catch (Exception e) {
            System.out.println("[CsatService] Could not resolve catalog ids for ticket "
                    + ticket.getTicketId() + ": " + e.getMessage());
        }
        if (changed) {
            ticketRepository.save(ticket);
        }
    }

    // ── Decode Token → Pre-filled Form Data ──────────────────────────────────

    /**
     * Decodes the Base64 survey token sent in the email link.
     * Returns pre-mapped ticket information AND the templateId so the frontend
     * can fetch the correct question set.
     */
    public SurveyTokenPayload decodeSurveyToken(String token) {
        try {
            String json = new String(Base64.getUrlDecoder().decode(token), StandardCharsets.UTF_8);
            SurveyTokenPayload payload = new SurveyTokenPayload();
            payload.setTicketId(extractLong(json, "ticketId"));
            payload.setTicketNumber(extractString(json, "ticketNumber"));
            payload.setRequesterName(extractString(json, "requesterName"));
            payload.setRequesterUserId(extractLong(json, "requesterUserId"));
            payload.setResolvedById(extractLong(json, "resolvedById"));
            payload.setResolvedByName(extractString(json, "resolvedByName"));
            payload.setCategoryName(extractString(json, "categoryName"));
            payload.setRequesterEmail(extractString(json, "requesterEmail"));
            payload.setTemplateId(extractLong(json, "templateId"));       // NEW
            payload.setServiceTypeId(extractLong(json, "serviceTypeId")); // NEW
            payload.setCategoryId(extractLong(json, "categoryId"));       // NEW
            payload.setSubcategoryId(extractLong(json, "subcategoryId")); // NEW
            return payload;
        } catch (Exception e) {
            throw new BadRequestException("Invalid or expired survey token.");
        }
    }

    // ── Submit Feedback ───────────────────────────────────────────────────────

    /**
     * Saves submitted feedback.
     * answers is a JSON string of { questionId → answer } map from the dynamic form.
     */
    public CsatSurveyResponse submitFeedback(SubmitFeedbackRequest req) {

        if (req.getTicketId() != null) {
            Optional<CsatSurvey> existing = csatRepository.findByTicketId(req.getTicketId());
            if (existing.isPresent() && existing.get().getRating() != null) {
                throw new BadRequestException("Feedback already submitted for this ticket.");
            }
        }

        CsatSurvey survey;
        if (req.getTicketId() != null) {
            survey = csatRepository.findByTicketId(req.getTicketId()).orElse(new CsatSurvey());
        } else {
            survey = new CsatSurvey();
        }

        survey.setResolvedById(req.getResolvedById());
        survey.setResolvedByName(req.getResolvedByName());
        survey.setCategoryName(req.getCategoryName());
        survey.setRating(req.getRating());
        survey.setComments(req.getComments());
        survey.setAnonymous(req.getAnonymous());
        survey.setSurveySent(true);
        survey.setAnswersJson(req.getAnswersJson()); // Store dynamic answers

        if (Boolean.TRUE.equals(req.getAnonymous())) {
            survey.setTicketId(null);
            survey.setTicketNumber(null);
            survey.setRequesterName(null);
            survey.setRequesterUserId(null);
        } else {
            survey.setTicketId(req.getTicketId());
            survey.setTicketNumber(req.getTicketNumber());
            survey.setRequesterName(req.getRequesterName());
            survey.setRequesterUserId(req.getRequesterUserId());
        }

        return CsatSurveyResponse.from(csatRepository.save(survey));
    }

    // ── ITSM Manager Dashboard ─────────────────────────────────────────────────

    public CsatDashboardSummary getDashboard(Long agentId, String category,
                                              LocalDateTime from, LocalDateTime to) {
        List<CsatSurvey> records;

        if (from != null && to != null) {
            records = csatRepository.findByDateRange(from, to);
        } else if (agentId != null) {
            records = csatRepository.findByResolvedByIdAndRatingIsNotNull(agentId);
        } else if (category != null && !category.isBlank()) {
            records = csatRepository.findByCategoryNameAndRatingIsNotNull(category);
        } else {
            records = csatRepository.findByRatingIsNotNull();
        }

        Double overall = csatRepository.findOverallAverageRating();
        if (overall == null) overall = 0.0;

        List<CsatSurveyResponse> responses = records.stream()
                .map(CsatSurveyResponse::from).toList();

        return new CsatDashboardSummary(overall, (long) records.size(), responses);
    }

    // ── Email Sender ──────────────────────────────────────────────────────────

    private void sendSurveyEmail(String to, String ticketNumber,
                                  String surveyLink, String userName,
                                  String templateName) {
        try {
            MimeMessage msg = mailSender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(msg, true, "UTF-8");
            helper.setFrom(fromAddress);
            helper.setTo(to);
            helper.setSubject("Feedback Request for Ticket " + ticketNumber);

            String body = "<html><body>"
                    + "<p>Hello " + escapeHtml(userName) + ",</p>"
                    + "<p>Your ticket <b>" + ticketNumber + "</b> has been closed.</p>"
                    + "<p>We would love to hear about your experience. Please take a moment to complete our feedback survey:</p>"
                    + "<p><a href='" + surveyLink + "' style='"
                    +    "background:#1976d2;color:#fff;padding:10px 20px;"
                    +    "text-decoration:none;border-radius:4px;display:inline-block'>"
                    +    "Provide Feedback"
                    + "</a></p>"
                    + "<p><small>Survey: " + escapeHtml(templateName) + "</small></p>"
                    + "<p>Thank you,<br/>Service Desk Team</p>"
                    + "</body></html>";

            helper.setText(body, true);
            mailSender.send(msg);
        } catch (Exception e) {
            System.err.println("[CsatService] Failed to send survey email to " + to
                    + ": " + e.getMessage());
        }
    }

    // ── Token helpers ─────────────────────────────────────────────────────────

    private String buildSurveyToken(Ticket ticket, String requesterEmail, Long templateId) {
        String json = "{"
            + "\"ticketId\":" + ticket.getTicketId() + ","
            + "\"ticketNumber\":\"" + ticket.getTicketNumber() + "\","
            + "\"requesterName\":\"" + safe(ticket.getRequesterName()) + "\","
            + "\"requesterUserId\":" + ticket.getUserId() + ","
            + "\"resolvedById\":" + ticket.getAssigneeId() + ","
            + "\"resolvedByName\":\"" + safe(ticket.getAssigneeName()) + "\","
            + "\"categoryName\":\"" + safe(ticket.getCategoryName()) + "\","
            + "\"requesterEmail\":\"" + requesterEmail + "\","
            + "\"templateId\":" + templateId + ","
            + "\"serviceTypeId\":" + (ticket.getTypeId() != null ? ticket.getTypeId() : "null") + ","
            + "\"categoryId\":" + (ticket.getCategoryId() != null ? ticket.getCategoryId() : "null") + ","
            + "\"subcategoryId\":" + (ticket.getSubCategoryId() != null ? ticket.getSubCategoryId() : "null")
            + "}";
        return Base64.getUrlEncoder().withoutPadding()
                     .encodeToString(json.getBytes(StandardCharsets.UTF_8));
    }

    private String safe(String s) { return s == null ? "" : s; }

    private String escapeHtml(String text) {
        if (text == null) return "";
        return text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }

    private String extractString(String json, String key) {
        String search = "\"" + key + "\":\"";
        int start = json.indexOf(search);
        if (start == -1) return null;
        start += search.length();
        int end = json.indexOf("\"", start);
        return end == -1 ? null : json.substring(start, end);
    }

    private Long extractLong(String json, String key) {
        String search = "\"" + key + "\":";
        int start = json.indexOf(search);
        if (start == -1) return null;
        start += search.length();
        int end = json.indexOf(",", start);
        if (end == -1) end = json.indexOf("}", start);
        if (end == -1) return null;
        String val = json.substring(start, end).trim();
        if (val.equals("null")) return null;
        try { return Long.parseLong(val); }
        catch (NumberFormatException e) { return null; }
    }
}
