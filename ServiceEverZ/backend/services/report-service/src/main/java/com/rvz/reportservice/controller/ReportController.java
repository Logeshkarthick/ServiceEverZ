package com.rvz.reportservice.controller;

import com.rvz.reportservice.dto.ReportDTO;
import com.rvz.reportservice.dto.ReportFilterDTO;
import com.rvz.reportservice.service.ReportService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.io.IOException;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

/**
 * REST controller for all ITSM report endpoints.
 *
 * <p>Base path: {@code /api/reports}
 *
 * <ul>
 *   <li>{@code GET /meta}                – categories + reports (each report has its OWN endpoint)</li>
 *   <li>{@code GET /run/{reportId}}      – run one report; accepts every filter in {@link ReportFilterDTO}
 *                                          (startDate, endDate, status, priority, categoryName, userName,
 *                                          page, size, ...)</li>
 *   <li>{@code GET /{group}/{name}}      – legacy paths (e.g. {@code /tickets/volume}) kept for compatibility</li>
 *   <li>{@code GET /export/{reportId}}   – CSV export of the same filtered data</li>
 * </ul>
 */
@RestController
@RequestMapping("/api/reports")
public class ReportController {

    private static final Logger log = LoggerFactory.getLogger(ReportController.class);

    private static final List<String> ALLOWED_ROLES = Arrays.asList(
            "ITSM_MANAGER", "ADMIN", "MANAGER", "AGENT"
    );

    /** legacy "group/name" path → report id. */
    private static final Map<String, String> LEGACY = Map.ofEntries(
            Map.entry("tickets/volume", "ticket-volume"),
            Map.entry("tickets/status-distribution", "ticket-status"),
            Map.entry("tickets/assignment", "assignment"),
            Map.entry("tickets/resolution", "ticket-resolution"),
            Map.entry("tickets/reopened", "reopened-tickets"),
            Map.entry("tickets/drafts", "draft-tickets"),
            Map.entry("tickets/advanced", "advanced-ticketing"),
            Map.entry("tickets/auto-closure", "auto-closure"),
            Map.entry("sla/compliance", "sla-compliance"),
            Map.entry("sla/breaches", "sla-breach"),
            Map.entry("sla/on-hold", "sla-on-hold"),
            Map.entry("sla/summary", "sla-summary"),
            Map.entry("sla/policy-effectiveness", "sla-policy"),
            Map.entry("users/activity", "user-activity"),
            Map.entry("users/role-distribution", "user-roles"),
            Map.entry("users/agent-workload", "agent-workload"),
            Map.entry("users/bulk-upload-audit", "bulk-upload-audit"),
            Map.entry("users/location-assignment", "location-assignment"),
            Map.entry("users/login-security", "login-security"),
            Map.entry("approvals/queue", "approval-status"),
            Map.entry("approvals/approver-performance", "approval-history"),
            Map.entry("approvals/change", "change-approval"),
            Map.entry("csat/scores", "csat-scores"),
            Map.entry("csat/agent-wise", "agent-csat"),
            Map.entry("csat/category-wise", "feedback-summary"),
            Map.entry("projects/overview", "project-status"),
            Map.entry("projects/resource-allocation", "resource-utilization"),
            Map.entry("projects/resource-changes", "resource-changes"),
            Map.entry("service-catalog/most-requested", "catalog-requests"),
            Map.entry("service-catalog/approval-rate", "catalog-fulfillment"),
            Map.entry("incidents/volume", "incident-volume"),
            Map.entry("incidents/problem-linkage", "problem-linkage"),
            Map.entry("incidents/rca", "incident-rca"),
            Map.entry("kb/article-usage", "kb-usage"),
            Map.entry("kb/quality", "kb-quality"),
            Map.entry("kb/authors", "kb-authors"),
            Map.entry("audit/trail", "audit-log"),
            Map.entry("audit/data-access", "compliance")
    );

    private final ReportService reportService;

    public ReportController(ReportService reportService) {
        this.reportService = reportService;
    }

    /** True when the X-User-Roles header is absent (internal call) or contains an allowed role. */
    private boolean hasReportAccess(HttpServletRequest request) {
        String rolesHeader = request.getHeader("X-User-Roles");
        if (rolesHeader == null || rolesHeader.isBlank()) {
            return true;
        }
        return Arrays.stream(rolesHeader.split(","))
                .map(String::trim)
                .anyMatch(r -> ALLOWED_ROLES.stream().anyMatch(r::equalsIgnoreCase));
    }

    @GetMapping("/meta")
    public ResponseEntity<List<Map<String, Object>>> getReportMeta(HttpServletRequest request) {
        if (!hasReportAccess(request)) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).build();
        }

        List<Map<String, Object>> categories = new java.util.ArrayList<>();

        // Helper — builds one report entry
        java.util.function.Function<Object[], Map<String, Object>> report = arr -> {
            Map<String, Object> m = new java.util.LinkedHashMap<>();
            m.put("id",          arr[0]);
            m.put("label",       arr[1]);
            m.put("description", arr[2]);
            m.put("endpoint",    "/api/reports/run/" + arr[0]);
            return m;
        };

        // ── Ticket Management ──────────────────────────────────────────────
        Map<String, Object> ticketing = new java.util.LinkedHashMap<>();
        ticketing.put("value", "ticket_management");
        ticketing.put("label", "Ticket Management");
        ticketing.put("reports", java.util.Arrays.asList(
            report.apply(new Object[]{"ticket-volume",      "Ticket Volume Report",              "Total tickets created over time",          "tickets/volume"}),
            report.apply(new Object[]{"ticket-status",      "Ticket Status Distribution Report", "Distribution of tickets by current status","tickets/status-distribution"}),
            report.apply(new Object[]{"assignment",         "Assignment Report",                 "Ticket assignment across agents and teams", "tickets/assignment"}),
            report.apply(new Object[]{"ticket-resolution",  "Ticket Resolution Report",          "Resolution times and closure rates",        "tickets/resolution"}),
            report.apply(new Object[]{"reopened-tickets",   "Reopened Tickets Report",           "Tickets reopened after resolution",         "tickets/reopened"}),
            report.apply(new Object[]{"draft-tickets",      "Draft Tickets Report",              "All tickets currently in draft status",     "tickets/drafts"}),
            report.apply(new Object[]{"advanced-ticketing", "Advanced Ticketing Report",         "Detailed ticketing analytics and trends",   "tickets/advanced"}),
            report.apply(new Object[]{"auto-closure",       "Auto-Closure Report",               "Tickets automatically closed by the system","tickets/auto-closure"})
        ));
        categories.add(ticketing);

        // ── SLA ───────────────────────────────────────────────────────────
        Map<String, Object> sla = new java.util.LinkedHashMap<>();
        sla.put("value", "sla");
        sla.put("label", "SLA");
        sla.put("reports", java.util.Arrays.asList(
            report.apply(new Object[]{"sla-breach",      "SLA Breach Report",      "Tickets that breached SLA thresholds",    "sla/breaches"}),
            report.apply(new Object[]{"sla-compliance",  "SLA Compliance Report",  "Overall SLA compliance rate over time",   "sla/compliance"}),
            report.apply(new Object[]{"sla-summary",     "SLA Summary Report",     "Summary of SLA performance by category",  "sla/summary"}),
            report.apply(new Object[]{"sla-policy",      "SLA Policy Effectiveness","Effectiveness of SLA policies",          "sla/policy-effectiveness"})
        ));
        categories.add(sla);

        // ── User Management ───────────────────────────────────────────────
        Map<String, Object> users = new java.util.LinkedHashMap<>();
        users.put("value", "user_management");
        users.put("label", "User Management");
        users.put("reports", java.util.Arrays.asList(
            report.apply(new Object[]{"user-activity",       "User Activity Report",        "Activity logs and engagement per user",      "users/activity"}),
            report.apply(new Object[]{"user-roles",          "User Roles Report",           "Distribution of roles across users",         "users/role-distribution"}),
            report.apply(new Object[]{"agent-workload",      "Agent Workload Report",       "Ticket load per agent over time",            "users/agent-workload"}),
            report.apply(new Object[]{"bulk-upload-audit",   "Bulk Upload Audit Report",    "History of bulk user uploads",               "users/bulk-upload-audit"}),
            report.apply(new Object[]{"location-assignment", "Location Assignment Report",  "Users by location assignment",               "users/location-assignment"}),
            report.apply(new Object[]{"login-security",      "Login & Security Report",     "Login attempts and security events",         "users/login-security"})
        ));
        categories.add(users);

        // ── Approval ──────────────────────────────────────────────────────
        Map<String, Object> approval = new java.util.LinkedHashMap<>();
        approval.put("value", "approval");
        approval.put("label", "Approval");
        approval.put("reports", java.util.Arrays.asList(
            report.apply(new Object[]{"approval-status",  "Approval Status Report",  "Current status of all pending approvals",        "approvals/queue"}),
            report.apply(new Object[]{"approval-history", "Approval History Report", "Historical approval decisions and timelines",    "approvals/approver-performance"}),
            report.apply(new Object[]{"change-approval",  "Change Approval Report",  "Change request approvals and decisions",         "approvals/change"})
        ));
        categories.add(approval);

        // ── CSAT / Feedback ───────────────────────────────────────────────
        Map<String, Object> csat = new java.util.LinkedHashMap<>();
        csat.put("value", "csat");
        csat.put("label", "CSAT / Feedback");
        csat.put("reports", java.util.Arrays.asList(
            report.apply(new Object[]{"csat-scores",      "CSAT Scores Report",  "Customer satisfaction scores over time",  "csat/scores"}),
            report.apply(new Object[]{"feedback-summary", "Feedback Summary",    "Aggregated feedback themes and ratings",  "csat/category-wise"}),
            report.apply(new Object[]{"agent-csat",       "Agent CSAT Report",   "CSAT scores broken down by agent",        "csat/agent-wise"})
        ));
        categories.add(csat);

        // ── Project & Resource ────────────────────────────────────────────
        Map<String, Object> project = new java.util.LinkedHashMap<>();
        project.put("value", "project_resource");
        project.put("label", "Project & Resource Management");
        project.put("reports", java.util.Arrays.asList(
            report.apply(new Object[]{"project-status",        "Project Status Report",       "Current status of all active projects",    "projects/overview"}),
            report.apply(new Object[]{"resource-utilization",  "Resource Utilization Report", "Resource allocation and utilization rates","projects/resource-allocation"}),
            report.apply(new Object[]{"resource-changes",      "Resource Changes Report",     "History of resource allocation changes",   "projects/resource-changes"})
        ));
        categories.add(project);

        // ── Service Catalog ───────────────────────────────────────────────
        Map<String, Object> catalog = new java.util.LinkedHashMap<>();
        catalog.put("value", "service_catalog");
        catalog.put("label", "Service Catalog");
        catalog.put("reports", java.util.Arrays.asList(
            report.apply(new Object[]{"catalog-requests",    "Catalog Requests Report", "All service catalog requests over time",  "service-catalog/most-requested"}),
            report.apply(new Object[]{"catalog-fulfillment", "Fulfillment Report",      "Fulfillment rates for catalog items",     "service-catalog/approval-rate"})
        ));
        categories.add(catalog);

        // ── Incidents ─────────────────────────────────────────────────────
        Map<String, Object> incidents = new java.util.LinkedHashMap<>();
        incidents.put("value", "incidents");
        incidents.put("label", "Incidents");
        incidents.put("reports", java.util.Arrays.asList(
            report.apply(new Object[]{"incident-volume",   "Incident Volume Report",   "Total incidents raised over time",        "incidents/volume"}),
            report.apply(new Object[]{"problem-linkage",   "Problem Linkage Report",   "Incidents linked to known problems",      "incidents/problem-linkage"}),
            report.apply(new Object[]{"incident-rca",      "RCA Report",               "Root cause analysis for incidents",       "incidents/rca"})
        ));
        categories.add(incidents);

        // ── Knowledge Base ────────────────────────────────────────────────
        Map<String, Object> kb = new java.util.LinkedHashMap<>();
        kb.put("value", "knowledge_base");
        kb.put("label", "Knowledge Base");
        kb.put("reports", java.util.Arrays.asList(
            report.apply(new Object[]{"kb-usage",    "Article Usage Report",  "Views and helpfulness of KB articles",   "kb/article-usage"}),
            report.apply(new Object[]{"kb-quality",  "KB Quality Report",     "Quality metrics for knowledge articles", "kb/quality"}),
            report.apply(new Object[]{"kb-authors",  "KB Authors Report",     "Contributions by KB authors",            "kb/authors"})
        ));
        categories.add(kb);

        // ── Audit & Compliance ────────────────────────────────────────────
        Map<String, Object> audit = new java.util.LinkedHashMap<>();
        audit.put("value", "audit_compliance");
        audit.put("label", "Audit & Compliance");
        audit.put("reports", java.util.Arrays.asList(
            report.apply(new Object[]{"audit-log",   "Audit Log Report",   "System-wide audit trail of changes",  "audit/trail"}),
            report.apply(new Object[]{"compliance",  "Compliance Report",  "Compliance metrics and violations",   "audit/data-access"})
        ));
        categories.add(audit);

        return ResponseEntity.ok(categories);
    }

    // ═══════════════════════════════════════════════════════════════════════
    // RUN A REPORT
    // ═══════════════════════════════════════════════════════════════════════

    /** GET /api/reports/run/{reportId} – every filter is bound onto {@link ReportFilterDTO}. */
    @GetMapping("/run/{reportId}")
    public ResponseEntity<ReportDTO> runReport(HttpServletRequest request,
                                               @PathVariable String reportId,
                                               @ModelAttribute ReportFilterDTO filter) {
        if (!hasReportAccess(request)) return ResponseEntity.status(HttpStatus.FORBIDDEN).build();
        log.info("GET /api/reports/run/{} filter: user={} category={} status={} page={} size={}",
                reportId, filter.getUserName(), filter.getCategoryName(), filter.getStatus(),
                filter.getPage(), filter.getSize());
        return ResponseEntity.ok(reportService.getReportById(reportId, filter));
    }

    /** Legacy paths, e.g. GET /api/reports/tickets/volume */
    @GetMapping("/{group}/{name}")
    public ResponseEntity<ReportDTO> runLegacy(HttpServletRequest request,
                                               @PathVariable String group,
                                               @PathVariable String name,
                                               @ModelAttribute ReportFilterDTO filter) {
        if (!hasReportAccess(request)) return ResponseEntity.status(HttpStatus.FORBIDDEN).build();
        String id = LEGACY.get(group + "/" + name);
        if (id == null) return ResponseEntity.notFound().build();
        return ResponseEntity.ok(reportService.getReportById(id, filter));
    }

    // ═══════════════════════════════════════════════════════════════════════
    // CSV EXPORT  →  /api/reports/export/{reportType}
    // ═══════════════════════════════════════════════════════════════════════

    @GetMapping("/export/{reportType}")
    public void exportCsv(HttpServletRequest request,
                          @PathVariable String reportType,
                          @ModelAttribute ReportFilterDTO filter,
                          HttpServletResponse response) throws IOException {
        if (!hasReportAccess(request)) {
            response.sendError(HttpServletResponse.SC_FORBIDDEN, "Access denied");
            return;
        }
        log.info("GET /api/reports/export/{}", reportType);
        filter.setPage(0);
        filter.setSize(10_000);
        reportService.exportReportAsCsv(reportType, filter, response);
    }
}
