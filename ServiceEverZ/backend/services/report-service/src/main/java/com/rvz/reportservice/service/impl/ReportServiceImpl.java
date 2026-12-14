package com.rvz.reportservice.service.impl;

import com.rvz.reportservice.dto.ReportDTO;
import com.rvz.reportservice.dto.ReportFilterDTO;
import com.rvz.reportservice.entity.*;
import com.rvz.reportservice.exception.InvalidFilterException;
import com.rvz.reportservice.mapper.ReportMapper;
import com.rvz.reportservice.repository.*;
import com.rvz.reportservice.service.ReportService;
import com.rvz.reportservice.specification.ReportSpecification;
import com.rvz.reportservice.specification.ReportSpecification.DraftMode;
import com.rvz.reportservice.util.CsvGeneratorUtil;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.Query;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.CriteriaQuery;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import jakarta.persistence.metamodel.Attribute;
import jakarta.persistence.metamodel.EntityType;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.io.IOException;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.*;
import java.util.stream.Collectors;

/**
 * Report generation.
 *
 * <p>Every report:
 * <ol>
 *   <li>builds a specification from <b>all</b> the filters that apply to its data source
 *       (see {@link ReportSpecification}),</li>
 *   <li>returns its own, distinct set of rows (list reports return records, aggregate reports return
 *       one row per group), and</li>
 *   <li>computes its summary numbers from the <b>same filtered data</b> as the rows, so the summary
 *       cards always agree with the table.</li>
 * </ol>
 */
@Service
@Transactional(readOnly = true)
public class ReportServiceImpl implements ReportService {

    private static final Logger log = LoggerFactory.getLogger(ReportServiceImpl.class);

    private static final int DEFAULT_PAGE_SIZE = 20;
    private static final int MAX_PAGE_SIZE     = 10_000;

    @PersistenceContext
    private EntityManager em;

    private final TicketRepository        ticketRepository;
    private final SLARepository           slaRepository;
    private final FeedbackRepository      feedbackRepository;
    private final AuditRepository         auditRepository;
    private final IncidentRepository      incidentRepository;
    private final ApprovalRepository      approvalRepository;
    private final ProjectRepository       projectRepository;
    private final UserRepository          userRepository;
    private final KnowledgeBaseRepository kbRepository;
    private final ReportMapper            reportMapper;
    private final CsvGeneratorUtil        csvGeneratorUtil;

    public ReportServiceImpl(TicketRepository ticketRepository, SLARepository slaRepository,
                             FeedbackRepository feedbackRepository, AuditRepository auditRepository,
                             IncidentRepository incidentRepository, ApprovalRepository approvalRepository,
                             ProjectRepository projectRepository, UserRepository userRepository,
                             KnowledgeBaseRepository kbRepository, ReportMapper reportMapper,
                             CsvGeneratorUtil csvGeneratorUtil) {
        this.ticketRepository   = ticketRepository;
        this.slaRepository      = slaRepository;
        this.feedbackRepository = feedbackRepository;
        this.auditRepository    = auditRepository;
        this.incidentRepository = incidentRepository;
        this.approvalRepository = approvalRepository;
        this.projectRepository  = projectRepository;
        this.userRepository     = userRepository;
        this.kbRepository       = kbRepository;
        this.reportMapper       = reportMapper;
        this.csvGeneratorUtil   = csvGeneratorUtil;
    }

    // ═══════════════════════════════════════════════════════════════════════
    // TICKET REPORTS
    // ═══════════════════════════════════════════════════════════════════════

    @Override
    public ReportDTO getTicketVolumeReport(ReportFilterDTO filter) {
        validateDateRange(filter);
        Specification<Ticket> spec = ReportSpecification.ticketFilter(filter);
        Page<Ticket> page = ticketRepository.findAll(spec, pageable(Ticket.class, filter));

        return fromPage("TICKET_VOLUME", "Ticket Volume Report", filter, page,
                page.getContent().stream().map(reportMapper::ticketToRow).collect(Collectors.toList()))
                .totalTickets(page.getTotalElements())
                .statusBreakdown(countBy(Ticket.class, spec, "status"))
                .priorityBreakdown(countBy(Ticket.class, spec, "priority"))
                .categoryBreakdown(countBy(Ticket.class, spec, "categoryName"))
                .trendData(dailyTrend(Ticket.class, spec, "createdAt"))
                .build();
    }

    @Override
    public ReportDTO getTicketStatusReport(ReportFilterDTO filter) {
        validateDateRange(filter);
        Specification<Ticket> spec = ReportSpecification.ticketFilter(filter);
        Page<Ticket> page = ticketRepository.findAll(spec, pageable(Ticket.class, filter));

        Map<String, Long> status = countBy(Ticket.class, spec, "status");
        long total = status.values().stream().mapToLong(Long::longValue).sum();

        return fromPage("TICKET_STATUS", "Ticket Status Distribution Report", filter, page,
                page.getContent().stream().map(reportMapper::ticketToRow).collect(Collectors.toList()))
                .totalTickets(total)
                .openTickets(status.getOrDefault("OPEN", 0L))
                .inProgressTickets(status.getOrDefault("IN_PROGRESS", 0L))
                .resolvedTickets(status.getOrDefault("RESOLVED", 0L))
                .closedTickets(status.getOrDefault("CLOSED", 0L))
                .reopenedTickets(status.getOrDefault("REOPENED", 0L))
                .cancelledTickets(status.getOrDefault("CANCELLED", 0L))
                .onHoldTickets(status.getOrDefault("ON_HOLD", 0L))
                .statusBreakdown(status)
                .priorityBreakdown(countBy(Ticket.class, spec, "priority"))
                .build();
    }

    @Override
    public ReportDTO getAssignmentReport(ReportFilterDTO filter) {
        validateDateRange(filter);
        Specification<Ticket> spec = ReportSpecification.ticketFilter(filter).and(ReportSpecification.ticketAssigned());
        Page<Ticket> page = ticketRepository.findAll(spec, pageable(Ticket.class, filter));

        Specification<Ticket> unassignedSpec = ReportSpecification.ticketFilter(filter)
                .and((root, query, cb) -> cb.or(cb.isNull(root.get("assigneeName")),
                        cb.equal(cb.trim(root.<String>get("assigneeName")), "")));
        long unassigned = ticketRepository.count(unassignedSpec);

        Map<String, Object> unassignedSummary = new LinkedHashMap<>();
        unassignedSummary.put("label", "Unassigned Tickets");
        unassignedSummary.put("count", unassigned);

        return fromPage("ASSIGNMENT", "Ticket Assignment Report", filter, page,
                page.getContent().stream().map(reportMapper::ticketAssignmentRow).collect(Collectors.toList()))
                .totalTickets(page.getTotalElements())
                .statusBreakdown(countBy(Ticket.class, spec, "status"))
                .assigneeBreakdown(countBy(Ticket.class, spec, "assigneeName"))
                .trendData(List.of(unassignedSummary))
                .build();
    }

    @Override
    public ReportDTO getTicketResolutionReport(ReportFilterDTO filter) {
        validateDateRange(filter);
        Specification<Ticket> spec = ReportSpecification.ticketFilter(filter)
                .and(ReportSpecification.ticketStatusIn(EnumSet.of(Ticket.TicketStatus.RESOLVED, Ticket.TicketStatus.CLOSED)));
        Page<Ticket> page = ticketRepository.findAll(spec, pageable(Ticket.class, filter));

        Map<String, Long> status = countBy(Ticket.class, spec, "status");
        return fromPage("TICKET_RESOLUTION", "Ticket Resolution Report", filter, page,
                page.getContent().stream().map(reportMapper::ticketResolutionRow).collect(Collectors.toList()))
                .resolvedTickets(status.getOrDefault("RESOLVED", 0L))
                .closedTickets(status.getOrDefault("CLOSED", 0L))
                .averageResolutionTimeMinutes(avg(Ticket.class, spec, "resolutionTimeMinutes"))
                .averageResponseTimeMinutes(avg(Ticket.class, spec, "responseTimeMinutes"))
                .statusBreakdown(status)
                .categoryBreakdown(countBy(Ticket.class, spec, "categoryName"))
                .assigneeBreakdown(countBy(Ticket.class, spec, "assigneeName"))
                .build();
    }

    @Override
    public ReportDTO getReopenedTicketsReport(ReportFilterDTO filter) {
        validateDateRange(filter);
        Specification<Ticket> spec = ReportSpecification.ticketFilter(filter).and(ReportSpecification.reopenedTickets());
        Page<Ticket> page = ticketRepository.findAll(spec, pageable(Ticket.class, filter));

        return fromPage("REOPENED", "Reopened Tickets Report", filter, page,
                page.getContent().stream().map(reportMapper::ticketToRow).collect(Collectors.toList()))
                .reopenedTickets(page.getTotalElements())
                .statusBreakdown(countBy(Ticket.class, spec, "status"))
                .categoryBreakdown(countBy(Ticket.class, spec, "categoryName"))
                .assigneeBreakdown(countBy(Ticket.class, spec, "assigneeName"))
                .build();
    }

    @Override
    public ReportDTO getDraftTicketsReport(ReportFilterDTO filter) {
        validateDateRange(filter);
        Specification<Ticket> spec = ReportSpecification.ticketFilter(filter, DraftMode.ONLY);
        Page<Ticket> page = ticketRepository.findAll(spec, pageable(Ticket.class, filter));

        return fromPage("DRAFT_TICKETS", "Draft Tickets Report", filter, page,
                page.getContent().stream().map(reportMapper::ticketToRow).collect(Collectors.toList()))
                .totalTickets(page.getTotalElements())
                .statusBreakdown(countBy(Ticket.class, spec, "status"))
                .categoryBreakdown(countBy(Ticket.class, spec, "categoryName"))
                .build();
    }

    @Override
    public ReportDTO getAdvancedTicketingReport(ReportFilterDTO filter) {
        validateDateRange(filter);
        Specification<Ticket> spec = ReportSpecification.ticketFilter(filter);
        Page<Ticket> page = ticketRepository.findAll(spec, pageable(Ticket.class, filter));

        return fromPage("ADVANCED_TICKETING", "Advanced Ticketing Report", filter, page,
                page.getContent().stream().map(reportMapper::ticketToRow).collect(Collectors.toList()))
                .totalTickets(page.getTotalElements())
                .averageResolutionTimeMinutes(avg(Ticket.class, spec, "resolutionTimeMinutes"))
                .averageResponseTimeMinutes(avg(Ticket.class, spec, "responseTimeMinutes"))
                .statusBreakdown(countBy(Ticket.class, spec, "status"))
                .priorityBreakdown(countBy(Ticket.class, spec, "priority"))
                .categoryBreakdown(countBy(Ticket.class, spec, "categoryName"))
                .assigneeBreakdown(countBy(Ticket.class, spec, "assigneeName"))
                .trendData(dailyTrend(Ticket.class, spec, "createdAt"))
                .build();
    }

    @Override
    public ReportDTO getAutoClosureReport(ReportFilterDTO filter) {
        validateDateRange(filter);
        Specification<Ticket> spec = ReportSpecification.ticketFilter(filter)
                .and(ReportSpecification.ticketStatusIn(EnumSet.of(Ticket.TicketStatus.CLOSED)));
        Page<Ticket> page = ticketRepository.findAll(spec, pageable(Ticket.class, filter));

        return fromPage("AUTO_CLOSURE", "Auto Closure Report", filter, page,
                page.getContent().stream().map(reportMapper::ticketToRow).collect(Collectors.toList()))
                .closedTickets(page.getTotalElements())
                .categoryBreakdown(countBy(Ticket.class, spec, "categoryName"))
                .build();
    }

    // ═══════════════════════════════════════════════════════════════════════
    // SLA REPORTS
    // ═══════════════════════════════════════════════════════════════════════

    @Override
    public ReportDTO getSlaComplianceReport(ReportFilterDTO filter) {
        validateDateRange(filter);
        Specification<SLA> spec = ReportSpecification.slaFilter(filter);
        Page<SLA> page = slaRepository.findAll(spec, pageable(SLA.class, filter));

        long breached = slaRepository.count(spec.and(ReportSpecification.slaBreachedOnly()));
        long total = page.getTotalElements();
        long compliant = total - breached;

        return fromPage("SLA_COMPLIANCE", "SLA Compliance Report", filter, page,
                page.getContent().stream().map(reportMapper::slaToRow).collect(Collectors.toList()))
                .slaCompliantCount(compliant)
                .slaBreachedCount(breached)
                .slaCompliancePercentage(percent(compliant, total))
                .averageResolutionTimeMinutes(avg(SLA.class, spec, "resolutionTimeMinutes"))
                .averageResponseTimeMinutes(avg(SLA.class, spec, "responseTimeMinutes"))
                .statusBreakdown(outcomeBreakdown(compliant, breached))
                .trendData(slaGroupedRows(slaRepository.findAll(spec), true))
                .build();
    }

    @Override
    public ReportDTO getSlaBreachReport(ReportFilterDTO filter) {
        validateDateRange(filter);
        Specification<SLA> spec = ReportSpecification.slaFilter(filter).and(ReportSpecification.slaBreachedOnly());
        Page<SLA> page = slaRepository.findAll(spec, pageable(SLA.class, filter));

        return fromPage("SLA_BREACH", "SLA Breach Report", filter, page,
                page.getContent().stream().map(reportMapper::slaToRow).collect(Collectors.toList()))
                .slaBreachedCount(page.getTotalElements())
                .averageResolutionTimeMinutes(avg(SLA.class, spec, "resolutionTimeMinutes"))
                .statusBreakdown(countBy(SLA.class, spec, "priority"))
                .build();
    }

    @Override
    public ReportDTO getSlaOnHoldReport(ReportFilterDTO filter) {
        validateDateRange(filter);
        // "On hold" is an SLA state – it is not combined with the caller's status filter.
        ReportFilterDTO f = copyWithoutStatus(filter);
        Specification<SLA> spec = ReportSpecification.slaFilter(f)
                .and((root, query, cb) -> cb.equal(
                        cb.lower(cb.function("replace", String.class, cb.trim(root.<String>get("status")),
                                cb.literal(" "), cb.literal("_"))), "on_hold"));
        Page<SLA> page = slaRepository.findAll(spec, pageable(SLA.class, filter));

        return fromPage("SLA_ON_HOLD", "SLA On Hold Report", filter, page,
                page.getContent().stream().map(reportMapper::slaToRow).collect(Collectors.toList()))
                .onHoldTickets(page.getTotalElements())
                .statusBreakdown(countBy(SLA.class, spec, "priority"))
                .build();
    }

    @Override
    public ReportDTO getSlaPolicyEffectivenessReport(ReportFilterDTO filter) {
        validateDateRange(filter);
        Specification<SLA> spec = ReportSpecification.slaFilter(filter);
        List<SLA> all = slaRepository.findAll(spec);

        // One row per priority policy.
        Map<String, List<SLA>> byPriority = all.stream().collect(Collectors.groupingBy(
                s -> label(s.getPriority(), "UNSPECIFIED"), TreeMap::new, Collectors.toList()));
        List<Map<String, Object>> rows = new ArrayList<>();
        byPriority.forEach((priority, list) -> rows.add(slaAggregateRow("priority", priority, list)));

        long breached = all.stream().filter(s -> Boolean.TRUE.equals(s.getBreached())).count();
        long compliant = all.size() - breached;

        return fromList("SLA_POLICY_EFFECTIVENESS", "SLA Policy Effectiveness Report", filter, rows)
                .slaCompliantCount(compliant)
                .slaBreachedCount(breached)
                .slaCompliancePercentage(percent(compliant, all.size()))
                .averageResolutionTimeMinutes(avg(SLA.class, spec, "resolutionTimeMinutes"))
                .averageResponseTimeMinutes(avg(SLA.class, spec, "responseTimeMinutes"))
                .statusBreakdown(outcomeBreakdown(compliant, breached))
                .build();
    }

    @Override
    public ReportDTO getSlaSummaryReport(ReportFilterDTO filter) {
        validateDateRange(filter);
        Specification<SLA> spec = ReportSpecification.slaFilter(filter);
        List<SLA> all = slaRepository.findAll(spec);

        long breached = all.stream().filter(s -> Boolean.TRUE.equals(s.getBreached())).count();
        long compliant = all.size() - breached;

        return fromList("SLA_SUMMARY", "SLA Summary Report", filter, slaGroupedRows(all, false))
                .slaCompliantCount(compliant)
                .slaBreachedCount(breached)
                .slaCompliancePercentage(percent(compliant, all.size()))
                .statusBreakdown(outcomeBreakdown(compliant, breached))
                .build();
    }

    // ═══════════════════════════════════════════════════════════════════════
    // USER / ADMIN REPORTS
    // ═══════════════════════════════════════════════════════════════════════

    @Override
    public ReportDTO getUserActivityReport(ReportFilterDTO filter) {
        validateDateRange(filter);
        return auditReport("USER_ACTIVITY", "User Activity Report", filter, ReportSpecification.auditFilter(filter));
    }

    @Override
    public ReportDTO getRoleDistributionReport(ReportFilterDTO filter) {
        validateDateRange(filter);
        Specification<User> spec = ReportSpecification.userAccountFilter(filter);
        Page<User> page = userRepository.findAll(spec, pageable(User.class, filter));

        return fromPage("ROLE_DISTRIBUTION", "Role Distribution Report", filter, page,
                page.getContent().stream().map(reportMapper::userToRow).collect(Collectors.toList()))
                .statusBreakdown(countBy(User.class, spec, "role"))
                .build();
    }

    @Override
    public ReportDTO getAgentWorkloadReport(ReportFilterDTO filter) {
        validateDateRange(filter);
        Specification<Ticket> spec = ReportSpecification.ticketFilter(filter).and(ReportSpecification.ticketAssigned());
        List<Ticket> tickets = ticketRepository.findAll(spec);

        Map<String, List<Ticket>> byAgent = tickets.stream().collect(Collectors.groupingBy(
                t -> t.getAssigneeName().trim(), TreeMap::new, Collectors.toList()));

        List<Map<String, Object>> rows = new ArrayList<>();
        byAgent.forEach((agent, list) -> {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("agentName",        agent);
            row.put("totalTickets",     (long) list.size());
            row.put("openTickets",      countStatus(list, Ticket.TicketStatus.OPEN));
            row.put("inProgressTickets",countStatus(list, Ticket.TicketStatus.IN_PROGRESS));
            row.put("onHoldTickets",    countStatus(list, Ticket.TicketStatus.ON_HOLD));
            row.put("resolvedTickets",  countStatus(list, Ticket.TicketStatus.RESOLVED));
            row.put("closedTickets",    countStatus(list, Ticket.TicketStatus.CLOSED));
            row.put("reopenedTickets",  countStatus(list, Ticket.TicketStatus.REOPENED));
            row.put("slaBreached",      list.stream().filter(t -> Boolean.TRUE.equals(t.getSlaBreached())).count());
            row.put("avgResolutionMinutes", averageOf(list.stream().map(Ticket::getResolutionTimeMinutes)));
            rows.add(row);
        });
        rows.sort((a, b) -> Long.compare((Long) b.get("totalTickets"), (Long) a.get("totalTickets")));

        Map<String, Long> workload = new LinkedHashMap<>();
        byAgent.forEach((agent, list) -> workload.put(agent, (long) list.size()));

        return fromList("AGENT_WORKLOAD", "Agent Workload Report", filter, rows)
                .totalTickets((long) tickets.size())
                .statusBreakdown(countBy(Ticket.class, spec, "status"))
                .assigneeBreakdown(workload)
                .build();
    }

    @Override
    public ReportDTO getBulkUploadAuditReport(ReportFilterDTO filter) {
        validateDateRange(filter);
        return auditReport("BULK_UPLOAD_AUDIT", "Bulk Upload Audit Report", filter,
                ReportSpecification.auditFilter(filter).and(ReportSpecification.auditMentionsAny("bulk")));
    }

    @Override
    public ReportDTO getLocationAssignmentReport(ReportFilterDTO filter) {
        validateDateRange(filter);
        Specification<User> spec = ReportSpecification.userAccountFilter(filter).and(ReportSpecification.userHasLocation());
        Pageable pageable = PageRequest.of(safePage(filter), safeSize(filter),
                Sort.by(Sort.Direction.ASC, "location", "firstName"));
        Page<User> page = userRepository.findAll(spec, pageable);

        return fromPage("LOCATION_ASSIGNMENT", "Location Assignment Report", filter, page,
                page.getContent().stream().map(reportMapper::userToRow).collect(Collectors.toList()))
                .statusBreakdown(countBy(User.class, spec, "location"))
                .build();
    }

    @Override
    public ReportDTO getLoginSecurityReport(ReportFilterDTO filter) {
        validateDateRange(filter);
        return auditReport("LOGIN_SECURITY", "Login Security Report", filter,
                ReportSpecification.auditFilter(filter).and(
                        ReportSpecification.auditMentionsAny("login", "logout", "password", "otp", "lock", "auth", "session")));
    }

    // ═══════════════════════════════════════════════════════════════════════
    // APPROVAL REPORTS
    // ═══════════════════════════════════════════════════════════════════════

    @Override
    public ReportDTO getApprovalQueueReport(ReportFilterDTO filter) {
        validateDateRange(filter);
        // Queue = approvals still waiting for a decision, unless the caller picked a specific status.
        Specification<Approval> spec = ReportSpecification.approvalFilter(filter);
        if (!StringUtils.hasText(filter.getStatus()) && !StringUtils.hasText(filter.getApprovalStatus())) {
            spec = spec.and(ReportSpecification.approvalStatusIn("PENDING"));
        }
        return approvalReport("APPROVAL_QUEUE", "Approval Queue Report", filter, spec);
    }

    @Override
    public ReportDTO getApproverPerformanceReport(ReportFilterDTO filter) {
        validateDateRange(filter);
        // History = approvals that have been decided.
        Specification<Approval> spec = ReportSpecification.approvalFilter(filter)
                .and(ReportSpecification.approvalStatusIn("APPROVED", "REJECTED"));
        return approvalReport("APPROVER_PERFORMANCE", "Approval History Report", filter, spec);
    }

    @Override
    public ReportDTO getChangeApprovalReport(ReportFilterDTO filter) {
        validateDateRange(filter);
        List<Map<String, Object>> rows = queryChangePlans(filter);

        Map<String, Long> status = new LinkedHashMap<>();
        for (Map<String, Object> r : rows) {
            status.merge(String.valueOf(r.get("status")), 1L, Long::sum);
        }
        return fromList("CHANGE_APPROVAL", "Change Approval Report", filter, rows)
                .statusBreakdown(status)
                .build();
    }

    // ═══════════════════════════════════════════════════════════════════════
    // CSAT REPORTS
    // ═══════════════════════════════════════════════════════════════════════

    @Override
    public ReportDTO getCsatScoreReport(ReportFilterDTO filter) {
        validateDateRange(filter);
        Specification<Feedback> spec = ReportSpecification.feedbackFilter(filter);
        Page<Feedback> page = feedbackRepository.findAll(spec, pageable(Feedback.class, filter));
        List<Feedback> all = feedbackRepository.findAll(spec);

        long positive = all.stream().filter(f -> f.getRating() != null && f.getRating() >= 4).count();
        long negative = all.stream().filter(f -> f.getRating() != null && f.getRating() <= 2).count();

        Map<String, Long> ratings = new LinkedHashMap<>();
        for (int r = 5; r >= 1; r--) {
            final int rating = r;
            ratings.put("RATING_" + r, all.stream().filter(f -> f.getRating() != null && f.getRating() == rating).count());
        }

        // Daily average rating.
        Map<LocalDate, List<Integer>> byDay = new TreeMap<>();
        for (Feedback f : all) {
            if (f.getSubmittedAt() != null && f.getRating() != null) {
                byDay.computeIfAbsent(f.getSubmittedAt().toLocalDate(), d -> new ArrayList<>()).add(f.getRating());
            }
        }
        List<Map<String, Object>> trend = new ArrayList<>();
        byDay.forEach((day, list) -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("date", day.toString());
            m.put("averageRating", round2(list.stream().mapToInt(Integer::intValue).average().orElse(0)));
            m.put("responses", (long) list.size());
            trend.add(m);
        });

        return fromPage("CSAT_SCORE", "CSAT Score Report", filter, page,
                page.getContent().stream().map(reportMapper::feedbackToRow).collect(Collectors.toList()))
                .averageCsatScore(all.isEmpty() ? null
                        : round2(all.stream().filter(f -> f.getRating() != null).mapToInt(Feedback::getRating).average().orElse(0)))
                .totalFeedbackCount((long) all.size())
                .positiveFeedbackCount(positive)
                .negativeFeedbackCount(negative)
                .statusBreakdown(ratings)
                .trendData(trend)
                .build();
    }

    @Override
    public ReportDTO getAgentCsatReport(ReportFilterDTO filter) {
        validateDateRange(filter);
        return csatGrouped("AGENT_CSAT", "Agent CSAT Report", filter, "agentName", Feedback::getResolvedByName);
    }

    @Override
    public ReportDTO getCategoryCsatReport(ReportFilterDTO filter) {
        validateDateRange(filter);
        return csatGrouped("CATEGORY_CSAT", "Category CSAT Report", filter, "categoryName", Feedback::getCategoryName);
    }

    private ReportDTO csatGrouped(String type, String title, ReportFilterDTO filter, String groupKey,
                                  java.util.function.Function<Feedback, String> groupBy) {
        Specification<Feedback> spec = ReportSpecification.feedbackFilter(filter);
        List<Feedback> all = feedbackRepository.findAll(spec);

        Map<String, List<Feedback>> groups = all.stream().collect(Collectors.groupingBy(
                f -> label(groupBy.apply(f), "Unassigned"), TreeMap::new, Collectors.toList()));

        List<Map<String, Object>> rows = new ArrayList<>();
        groups.forEach((name, list) -> {
            List<Feedback> rated = list.stream().filter(f -> f.getRating() != null).collect(Collectors.toList());
            long positive = rated.stream().filter(f -> f.getRating() >= 4).count();
            long neutral  = rated.stream().filter(f -> f.getRating() == 3).count();
            long negative = rated.stream().filter(f -> f.getRating() <= 2).count();
            Map<String, Object> row = new LinkedHashMap<>();
            row.put(groupKey,          name);
            row.put("totalResponses",  (long) list.size());
            row.put("averageRating",   rated.isEmpty() ? null : round2(rated.stream().mapToInt(Feedback::getRating).average().orElse(0)));
            row.put("positiveCount",   positive);
            row.put("neutralCount",    neutral);
            row.put("negativeCount",   negative);
            row.put("satisfactionRate", percent(positive, rated.size()));
            rows.add(row);
        });
        rows.sort((a, b) -> Long.compare((Long) b.get("totalResponses"), (Long) a.get("totalResponses")));

        Double avgAll = all.stream().filter(f -> f.getRating() != null).mapToInt(Feedback::getRating).average().isPresent()
                ? round2(all.stream().filter(f -> f.getRating() != null).mapToInt(Feedback::getRating).average().orElse(0)) : null;

        return fromList(type, title, filter, rows)
                .averageCsatScore(avgAll)
                .totalFeedbackCount((long) all.size())
                .build();
    }

    // ═══════════════════════════════════════════════════════════════════════
    // PROJECT / RESOURCE REPORTS
    // ═══════════════════════════════════════════════════════════════════════

    @Override
    public ReportDTO getProjectOverviewReport(ReportFilterDTO filter) {
        validateDateRange(filter);
        Specification<Project> spec = ReportSpecification.projectFilter(filter);
        Page<Project> page = projectRepository.findAll(spec, pageable(Project.class, filter));

        return fromPage("PROJECT_OVERVIEW", "Project Overview Report", filter, page,
                page.getContent().stream().map(reportMapper::projectToRow).collect(Collectors.toList()))
                .statusBreakdown(countBy(Project.class, spec, "status"))
                .build();
    }

    @Override
    public ReportDTO getResourceAllocationReport(ReportFilterDTO filter) {
        validateDateRange(filter);
        Specification<Project> spec = ReportSpecification.projectFilter(filter);
        List<Project> projects = projectRepository.findAll(spec, Sort.by(Sort.Direction.ASC, "projectName"));

        List<Map<String, Object>> rows = new ArrayList<>();
        for (Project p : projects) {
            Set<User> members = p.getMembers() == null ? Collections.emptySet() : p.getMembers();
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("projectName",  p.getProjectName());
            row.put("projectCode",  p.getProjectCode());
            row.put("ownerName",    p.getOwnerName());
            row.put("status",       p.getStatus());
            row.put("memberCount",  (long) members.size());
            row.put("members",      members.stream()
                    .map(u -> ((u.getFirstName() == null ? "" : u.getFirstName()) + " "
                             + (u.getLastName() == null ? "" : u.getLastName())).trim())
                    .sorted().collect(Collectors.joining(", ")));
            row.put("startDate",    p.getStartDate());
            row.put("endDate",      p.getEndDate());
            rows.add(row);
        }
        return fromList("RESOURCE_ALLOCATION", "Resource Allocation Report", filter, rows)
                .statusBreakdown(countBy(Project.class, spec, "status"))
                .build();
    }

    @Override
    public ReportDTO getResourceChangeHistoryReport(ReportFilterDTO filter) {
        validateDateRange(filter);
        return auditReport("RESOURCE_CHANGE_HISTORY", "Resource Change History Report", filter,
                ReportSpecification.auditFilter(filter).and(
                        ReportSpecification.auditMentionsAny("project", "resource", "assign", "member")));
    }

    // ═══════════════════════════════════════════════════════════════════════
    // SERVICE CATALOG REPORTS
    // ═══════════════════════════════════════════════════════════════════════

    @Override
    public ReportDTO getMostRequestedServicesReport(ReportFilterDTO filter) {
        validateDateRange(filter);
        Specification<Ticket> spec = ReportSpecification.ticketFilter(filter).and(ReportSpecification.ticketHasItem());
        List<Ticket> tickets = ticketRepository.findAll(spec);

        // One row per requested service item.
        Map<String, List<Ticket>> byItem = tickets.stream().collect(Collectors.groupingBy(
                t -> label(t.getCategoryName(), "-") + "\u0001" + label(t.getSubCategoryName(), "-") + "\u0001" + t.getItemName().trim(),
                LinkedHashMap::new, Collectors.toList()));

        List<Map<String, Object>> rows = new ArrayList<>();
        byItem.forEach((key, list) -> {
            String[] parts = key.split("\u0001", 3);
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("serviceName",     parts[2]);
            row.put("categoryName",    parts[0]);
            row.put("subCategoryName", parts[1]);
            row.put("requestCount",    (long) list.size());
            row.put("fulfilledCount",  list.stream().filter(t -> t.getStatus() == Ticket.TicketStatus.RESOLVED
                                                             || t.getStatus() == Ticket.TicketStatus.CLOSED).count());
            row.put("lastRequestedAt", list.stream().map(Ticket::getCreatedAt).filter(Objects::nonNull)
                                           .max(Comparator.naturalOrder()).orElse(null));
            rows.add(row);
        });
        rows.sort((a, b) -> Long.compare((Long) b.get("requestCount"), (Long) a.get("requestCount")));

        return fromList("MOST_REQUESTED_SERVICES", "Most Requested Services Report", filter, rows)
                .totalTickets((long) tickets.size())
                .statusBreakdown(countBy(Ticket.class, spec, "status"))
                .categoryBreakdown(countBy(Ticket.class, spec, "categoryName"))
                .build();
    }

    @Override
    public ReportDTO getServiceApprovalRateReport(ReportFilterDTO filter) {
        validateDateRange(filter);
        Specification<Ticket> spec = ReportSpecification.ticketFilter(filter);
        List<Ticket> tickets = ticketRepository.findAll(spec);

        Map<String, List<Ticket>> byCategory = tickets.stream().collect(Collectors.groupingBy(
                t -> label(t.getCategoryName(), "Uncategorised"), TreeMap::new, Collectors.toList()));

        List<Map<String, Object>> rows = new ArrayList<>();
        byCategory.forEach((category, list) -> {
            long fulfilled = list.stream().filter(t -> t.getStatus() == Ticket.TicketStatus.RESOLVED
                                                    || t.getStatus() == Ticket.TicketStatus.CLOSED).count();
            long cancelled = countStatus(list, Ticket.TicketStatus.CANCELLED);
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("categoryName",    category);
            row.put("totalRequests",   (long) list.size());
            row.put("fulfilledCount",  fulfilled);
            row.put("pendingCount",    list.size() - fulfilled - cancelled);
            row.put("cancelledCount",  cancelled);
            row.put("fulfillmentRate", percent(fulfilled, list.size()));
            rows.add(row);
        });
        rows.sort((a, b) -> Long.compare((Long) b.get("totalRequests"), (Long) a.get("totalRequests")));

        return fromList("SERVICE_APPROVAL_RATE", "Service Fulfilment Report", filter, rows)
                .totalTickets((long) tickets.size())
                .statusBreakdown(countBy(Ticket.class, spec, "status"))
                .build();
    }

    // ═══════════════════════════════════════════════════════════════════════
    // INCIDENT / PROBLEM REPORTS
    // ═══════════════════════════════════════════════════════════════════════

    @Override
    public ReportDTO getIncidentVolumeReport(ReportFilterDTO filter) {
        validateDateRange(filter);
        Specification<Incident> spec = ReportSpecification.incidentFilter(filter);
        Page<Incident> page = incidentRepository.findAll(spec, pageable(Incident.class, filter));

        return fromPage("INCIDENT_VOLUME", "Incident Volume Report", filter, page,
                page.getContent().stream().map(reportMapper::incidentToRow).collect(Collectors.toList()))
                .totalIncidents(page.getTotalElements())
                .statusBreakdown(countBy(Incident.class, spec, "status"))
                .priorityBreakdown(countBy(Incident.class, spec, "priority"))
                .categoryBreakdown(countBy(Incident.class, spec, "categoryName"))
                .trendData(dailyTrend(Incident.class, spec, "createdAt"))
                .build();
    }

    @Override
    public ReportDTO getProblemIncidentLinkageReport(ReportFilterDTO filter) {
        validateDateRange(filter);
        Specification<Incident> spec = ReportSpecification.incidentFilter(filter);
        List<Incident> incidents = incidentRepository.findAll(spec);

        // Incidents that share a category / sub-category are candidates for one underlying problem.
        Map<String, List<Incident>> groups = incidents.stream().collect(Collectors.groupingBy(
                i -> label(i.getCategoryName(), "Uncategorised") + "\u0001" + label(i.getSubCategoryName(), "-"),
                LinkedHashMap::new, Collectors.toList()));

        List<Map<String, Object>> rows = new ArrayList<>();
        groups.forEach((key, list) -> {
            String[] parts = key.split("\u0001", 2);
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("categoryName",    parts[0]);
            row.put("subCategoryName", parts[1]);
            row.put("incidentCount",   (long) list.size());
            row.put("openIncidents",   list.stream().filter(i -> !isResolved(i.getStatus())).count());
            row.put("resolvedIncidents", list.stream().filter(i -> isResolved(i.getStatus())).count());
            row.put("linkedTickets",   list.stream().map(Incident::getTicketNumber).filter(Objects::nonNull)
                                           .limit(10).collect(Collectors.joining(", ")));
            row.put("lastOccurredAt",  list.stream().map(Incident::getOccurredAt).filter(Objects::nonNull)
                                           .max(Comparator.naturalOrder()).orElse(null));
            rows.add(row);
        });
        rows.sort((a, b) -> Long.compare((Long) b.get("incidentCount"), (Long) a.get("incidentCount")));

        return fromList("PROBLEM_INCIDENT_LINKAGE", "Problem Incident Linkage Report", filter, rows)
                .totalIncidents((long) incidents.size())
                .statusBreakdown(countBy(Incident.class, spec, "status"))
                .build();
    }

    @Override
    public ReportDTO getRootCauseAnalysisReport(ReportFilterDTO filter) {
        validateDateRange(filter);
        Specification<Incident> spec = ReportSpecification.incidentFilter(filter)
                .and(ReportSpecification.incidentHasResolutionNotes());
        Page<Incident> page = incidentRepository.findAll(spec, pageable(Incident.class, filter));

        return fromPage("ROOT_CAUSE_ANALYSIS", "Root Cause Analysis Report", filter, page,
                page.getContent().stream().map(reportMapper::incidentRcaRow).collect(Collectors.toList()))
                .totalIncidents(page.getTotalElements())
                .statusBreakdown(countBy(Incident.class, spec, "status"))
                .categoryBreakdown(countBy(Incident.class, spec, "categoryName"))
                .build();
    }

    // ═══════════════════════════════════════════════════════════════════════
    // KNOWLEDGE BASE REPORTS
    // ═══════════════════════════════════════════════════════════════════════

    @Override
    public ReportDTO getKbArticleUsageReport(ReportFilterDTO filter) {
        validateDateRange(filter);
        Specification<KnowledgeBase> spec = ReportSpecification.kbFilter(filter);
        Page<KnowledgeBase> page = kbRepository.findAll(spec, pageable(KnowledgeBase.class, filter));

        return fromPage("KB_ARTICLE_USAGE", "KB Article Usage Report", filter, page,
                page.getContent().stream().map(reportMapper::kbToRow).collect(Collectors.toList()))
                .statusBreakdown(countBy(KnowledgeBase.class, spec, "status"))
                .categoryBreakdown(countBy(KnowledgeBase.class, spec, "category"))
                .build();
    }

    @Override
    public ReportDTO getArticleQualityReport(ReportFilterDTO filter) {
        validateDateRange(filter);
        Specification<KnowledgeBase> spec = ReportSpecification.kbFilter(filter);
        Page<KnowledgeBase> page = kbRepository.findAll(spec, pageable(KnowledgeBase.class, filter));

        return fromPage("ARTICLE_QUALITY", "Article Quality Report", filter, page,
                page.getContent().stream().map(reportMapper::kbQualityRow).collect(Collectors.toList()))
                .statusBreakdown(countBy(KnowledgeBase.class, spec, "status"))
                .build();
    }

    @Override
    public ReportDTO getKbAuthorReport(ReportFilterDTO filter) {
        validateDateRange(filter);
        Specification<KnowledgeBase> spec = ReportSpecification.kbFilter(filter);
        List<KnowledgeBase> articles = kbRepository.findAll(spec);

        Map<String, List<KnowledgeBase>> byAuthor = articles.stream().collect(Collectors.groupingBy(
                a -> label(a.getAuthorName(), "Unknown"), TreeMap::new, Collectors.toList()));

        List<Map<String, Object>> rows = new ArrayList<>();
        byAuthor.forEach((author, list) -> {
            long helpful = list.stream().mapToLong(a -> a.getHelpfulCount() == null ? 0 : a.getHelpfulCount()).sum();
            long notHelpful = list.stream().mapToLong(a -> a.getNotHelpfulCount() == null ? 0 : a.getNotHelpfulCount()).sum();
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("authorName",      author);
            row.put("totalArticles",   (long) list.size());
            row.put("publishedArticles", list.stream().filter(a -> a.getStatus() == KnowledgeBase.KBStatus.PUBLISHED).count());
            row.put("totalViews",      list.stream().mapToLong(a -> a.getViewCount() == null ? 0 : a.getViewCount()).sum());
            row.put("helpfulVotes",    helpful);
            row.put("notHelpfulVotes", notHelpful);
            row.put("helpfulnessRate", (helpful + notHelpful) == 0 ? null : percent(helpful, helpful + notHelpful));
            rows.add(row);
        });
        rows.sort((a, b) -> Long.compare((Long) b.get("totalArticles"), (Long) a.get("totalArticles")));

        return fromList("KB_AUTHOR", "KB Author Report", filter, rows)
                .statusBreakdown(countBy(KnowledgeBase.class, spec, "status"))
                .build();
    }

    // ═══════════════════════════════════════════════════════════════════════
    // AUDIT REPORTS
    // ═══════════════════════════════════════════════════════════════════════

    @Override
    public ReportDTO getAuditTrailReport(ReportFilterDTO filter) {
        validateDateRange(filter);
        return auditReport("AUDIT_TRAIL", "Audit Trail Report", filter, ReportSpecification.auditFilter(filter));
    }

    /** Compliance view: data-access style actions plus every failed action. */
    private ReportDTO getDataAccessReport(ReportFilterDTO filter) {
        validateDateRange(filter);
        Specification<Audit> spec = ReportSpecification.auditFilter(filter).and(
                ReportSpecification.auditActionAny("view", "read", "export", "download", "access", "report")
                        .or(ReportSpecification.auditFailedOnly()));
        return auditReport("DATA_ACCESS", "Compliance Report", filter, spec);
    }

    // ═══════════════════════════════════════════════════════════════════════
    // DISPATCH  +  CSV EXPORT
    // ═══════════════════════════════════════════════════════════════════════

    @Override
    public ReportDTO getReportById(String reportId, ReportFilterDTO filter) {
        if (reportId == null) {
            throw new InvalidFilterException("reportType", null, "Report type is required");
        }
        return switch (reportId.trim().toLowerCase()) {
            case "ticket-volume",   "tickets-volume"                     -> getTicketVolumeReport(filter);
            case "ticket-status",   "tickets-status"                     -> getTicketStatusReport(filter);
            case "assignment",      "tickets-assignment"                 -> getAssignmentReport(filter);
            case "ticket-resolution","tickets-resolution"                -> getTicketResolutionReport(filter);
            case "reopened-tickets","tickets-reopened", "reopened"       -> getReopenedTicketsReport(filter);
            case "draft-tickets",   "tickets-drafts"                     -> getDraftTicketsReport(filter);
            case "advanced-ticketing","tickets-advanced"                 -> getAdvancedTicketingReport(filter);
            case "auto-closure",    "tickets-auto-closure"               -> getAutoClosureReport(filter);
            case "sla-breach",      "sla-breaches"                       -> getSlaBreachReport(filter);
            case "sla-compliance"                                        -> getSlaComplianceReport(filter);
            case "sla-summary"                                           -> getSlaSummaryReport(filter);
            case "sla-on-hold"                                           -> getSlaOnHoldReport(filter);
            case "sla-policy"                                            -> getSlaPolicyEffectivenessReport(filter);
            case "user-activity",   "users-activity"                     -> getUserActivityReport(filter);
            case "user-roles"                                            -> getRoleDistributionReport(filter);
            case "agent-workload"                                        -> getAgentWorkloadReport(filter);
            case "bulk-upload-audit"                                     -> getBulkUploadAuditReport(filter);
            case "location-assignment"                                   -> getLocationAssignmentReport(filter);
            case "login-security"                                        -> getLoginSecurityReport(filter);
            case "approval-status", "approvals-queue"                    -> getApprovalQueueReport(filter);
            case "approval-history"                                      -> getApproverPerformanceReport(filter);
            case "change-approval", "approvals-change"                   -> getChangeApprovalReport(filter);
            case "csat-scores",     "csat-score", "csat-scores-report"   -> getCsatScoreReport(filter);
            case "feedback-summary"                                      -> getCategoryCsatReport(filter);
            case "agent-csat"                                            -> getAgentCsatReport(filter);
            case "project-status"                                        -> getProjectOverviewReport(filter);
            case "resource-utilization"                                  -> getResourceAllocationReport(filter);
            case "resource-changes"                                      -> getResourceChangeHistoryReport(filter);
            case "catalog-requests"                                      -> getMostRequestedServicesReport(filter);
            case "catalog-fulfillment"                                   -> getServiceApprovalRateReport(filter);
            case "incident-volume"                                       -> getIncidentVolumeReport(filter);
            case "problem-linkage"                                       -> getProblemIncidentLinkageReport(filter);
            case "incident-rca"                                          -> getRootCauseAnalysisReport(filter);
            case "kb-usage"                                              -> getKbArticleUsageReport(filter);
            case "kb-quality"                                            -> getArticleQualityReport(filter);
            case "kb-authors"                                            -> getKbAuthorReport(filter);
            case "audit-log",       "audit-trail"                        -> getAuditTrailReport(filter);
            case "compliance"                                            -> getDataAccessReport(filter);
            default -> throw new InvalidFilterException("reportType", reportId,
                    "Unknown report type. Use one of the report ids returned by /api/reports/meta");
        };
    }

    @Override
    public void exportReportAsCsv(String reportType, ReportFilterDTO filter,
                                  HttpServletResponse response) throws IOException {
        log.info("Exporting CSV for reportType={}", reportType);
        ReportDTO report = getReportById(reportType, exportFilter(filter));
        csvGeneratorUtil.writeToResponse(response, reportType, report.getRows());
        log.info("CSV export completed for reportType={}, rows={}", reportType, report.getTotalRecords());
    }

    /** Same filters, but everything on a single page (capped) so exports contain the whole filtered set. */
    private ReportFilterDTO exportFilter(ReportFilterDTO f) {
        return ReportFilterDTO.create()
                .startDate(f.getStartDate()).endDate(f.getEndDate())
                .searchKeyword(f.getSearchKeyword())
                .status(f.getStatus()).priority(f.getPriority())
                .categoryName(f.getCategoryName()).subCategoryName(f.getSubCategoryName())
                .assigneeName(f.getAssigneeName()).assigneeId(f.getAssigneeId())
                .userId(f.getUserId()).userName(f.getUserName())
                .projectId(f.getProjectId()).department(f.getDepartment()).location(f.getLocation())
                .slaBreached(f.getSlaBreached()).approvalStatus(f.getApprovalStatus())
                .incidentSource(f.getIncidentSource())
                .minRating(f.getMinRating()).maxRating(f.getMaxRating())
                .page(0).size(MAX_PAGE_SIZE)
                .sortBy(f.getSortBy()).sortDirection(f.getSortDirection())
                .build();
    }

    // ═══════════════════════════════════════════════════════════════════════
    // SHARED REPORT SHAPES
    // ═══════════════════════════════════════════════════════════════════════

    private ReportDTO auditReport(String type, String title, ReportFilterDTO filter, Specification<Audit> spec) {
        Page<Audit> page = auditRepository.findAll(spec, pageable(Audit.class, filter));
        return fromPage(type, title, filter, page,
                page.getContent().stream().map(reportMapper::auditToRow).collect(Collectors.toList()))
                .statusBreakdown(outcomeMap(countBy(Audit.class, spec, "success")))
                .trendData(countRows(countBy(Audit.class, spec, "action"), "action"))
                .build();
    }

    private ReportDTO approvalReport(String type, String title, ReportFilterDTO filter, Specification<Approval> spec) {
        Page<Approval> page = approvalRepository.findAll(spec, pageable(Approval.class, filter));
        return fromPage(type, title, filter, page,
                page.getContent().stream().map(reportMapper::approvalToRow).collect(Collectors.toList()))
                .statusBreakdown(countBy(Approval.class, spec, "overallStatus"))
                .build();
    }

    // ═══════════════════════════════════════════════════════════════════════
    // AGGREGATION / QUERY HELPERS
    // ═══════════════════════════════════════════════════════════════════════

    /** GROUP BY {@code attr} over the filtered rows → {value → count}. */
    private <T> Map<String, Long> countBy(Class<T> type, Specification<T> spec, String attr) {
        CriteriaBuilder cb = em.getCriteriaBuilder();
        CriteriaQuery<Object[]> q = cb.createQuery(Object[].class);
        Root<T> root = q.from(type);
        Predicate p = spec.toPredicate(root, q, cb);
        q.multiselect(root.get(attr), cb.count(root));
        if (p != null) q.where(p);
        q.groupBy(root.get(attr));

        Map<String, Long> out = new LinkedHashMap<>();
        for (Object[] r : em.createQuery(q).getResultList()) {
            String key = (r[0] == null || String.valueOf(r[0]).isBlank()) ? "UNASSIGNED" : String.valueOf(r[0]);
            out.merge(key, ((Number) r[1]).longValue(), Long::sum);
        }
        return sortByCountDesc(out);
    }

    /** AVG({@code attr}) over the filtered rows, rounded to 2 decimals (null when there are no values). */
    private <T> Double avg(Class<T> type, Specification<T> spec, String attr) {
        CriteriaBuilder cb = em.getCriteriaBuilder();
        CriteriaQuery<Double> q = cb.createQuery(Double.class);
        Root<T> root = q.from(type);
        Predicate p = spec.toPredicate(root, q, cb);
        q.select(cb.avg(root.<Number>get(attr)));
        if (p != null) q.where(p);
        Double v = em.createQuery(q).getSingleResult();
        return v == null ? null : round2(v);
    }

    /** Rows per calendar day: [{date: yyyy-MM-dd, count: n}, ...]. */
    private <T> List<Map<String, Object>> dailyTrend(Class<T> type, Specification<T> spec, String attr) {
        CriteriaBuilder cb = em.getCriteriaBuilder();
        CriteriaQuery<LocalDateTime> q = cb.createQuery(LocalDateTime.class);
        Root<T> root = q.from(type);
        Predicate p = spec.toPredicate(root, q, cb);
        q.select(root.<LocalDateTime>get(attr));
        if (p != null) q.where(p);

        Map<LocalDate, Long> perDay = new TreeMap<>();
        for (LocalDateTime dt : em.createQuery(q).getResultList()) {
            if (dt != null) perDay.merge(dt.toLocalDate(), 1L, Long::sum);
        }
        List<Map<String, Object>> out = new ArrayList<>();
        perDay.forEach((d, c) -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("date", d.toString());
            m.put("count", c);
            out.add(m);
        });
        return out;
    }

    private List<Map<String, Object>> slaGroupedRows(List<SLA> all, boolean includeAssignee) {
        List<Map<String, Object>> rows = new ArrayList<>();
        Map<String, List<SLA>> byCategory = all.stream().collect(Collectors.groupingBy(
                s -> label(s.getCategoryName(), "Uncategorised"), TreeMap::new, Collectors.toList()));
        byCategory.forEach((cat, list) -> {
            Map<String, Object> row = slaAggregateRow("categoryName", cat, list);
            if (includeAssignee) row.put("groupBy", "CATEGORY");
            rows.add(row);
        });
        if (includeAssignee) {
            Map<String, List<SLA>> byAssignee = all.stream().collect(Collectors.groupingBy(
                    s -> label(s.getAssigneeName(), "Unassigned"), TreeMap::new, Collectors.toList()));
            byAssignee.forEach((name, list) -> {
                Map<String, Object> row = slaAggregateRow("assigneeName", name, list);
                row.put("groupBy", "ASSIGNEE");
                rows.add(row);
            });
        }
        return rows;
    }

    private Map<String, Object> slaAggregateRow(String groupKey, String groupValue, List<SLA> list) {
        long breached = list.stream().filter(s -> Boolean.TRUE.equals(s.getBreached())).count();
        long compliant = list.size() - breached;
        Map<String, Object> row = new LinkedHashMap<>();
        row.put(groupKey,              groupValue);
        row.put("totalTickets",        (long) list.size());
        row.put("compliantCount",      compliant);
        row.put("breachedCount",       breached);
        row.put("compliancePercentage", percent(compliant, list.size()));
        row.put("avgResponseMinutes",   averageOf(list.stream().map(SLA::getResponseTimeMinutes)));
        row.put("avgResolutionMinutes", averageOf(list.stream().map(SLA::getResolutionTimeMinutes)));
        return row;
    }

    /**
     * Change approvals live in the change-management service's {@code change_plans} table.
     * They are read with a plain read-only native query so the report service never owns (or
     * accidentally alters) that table's schema.
     */
    @SuppressWarnings("unchecked")
    private List<Map<String, Object>> queryChangePlans(ReportFilterDTO f) {
        Query exists = em.createNativeQuery(
                "SELECT COUNT(*) FROM information_schema.tables "
              + "WHERE table_schema = DATABASE() AND table_name = 'change_plans'");
        if (((Number) exists.getSingleResult()).longValue() == 0) {
            log.warn("change_plans table not found – Change Approval report is empty");
            return new ArrayList<>();
        }

        StringBuilder sql = new StringBuilder(
                "SELECT change_number, title, change_type, priority, status, submitted_at, decision_at, "
              + "manager_comment, revision_count, created_at FROM change_plans WHERE 1=1");
        Map<String, Object> params = new LinkedHashMap<>();

        if (f.getStartDate() != null) { sql.append(" AND created_at >= :start"); params.put("start", f.getStartDate().atStartOfDay()); }
        if (f.getEndDate() != null)   { sql.append(" AND created_at <= :end");   params.put("end", f.getEndDate().atTime(LocalTime.MAX)); }
        if (StringUtils.hasText(f.getStatus())) {
            sql.append(" AND LOWER(REPLACE(TRIM(status), ' ', '_')) = :status");
            params.put("status", f.getStatus().trim().toLowerCase().replace(' ', '_'));
        }
        if (StringUtils.hasText(f.getPriority())) {
            sql.append(" AND LOWER(TRIM(priority)) = :priority");
            params.put("priority", f.getPriority().trim().toLowerCase());
        }
        if (StringUtils.hasText(f.getSearchKeyword())) {
            sql.append(" AND (LOWER(change_number) LIKE :kw OR LOWER(title) LIKE :kw)");
            params.put("kw", "%" + f.getSearchKeyword().trim().toLowerCase() + "%");
        }
        if (f.getUserId() != null) {
            sql.append(" AND created_by_sp_id = :uid");
            params.put("uid", f.getUserId());
        }
        if (StringUtils.hasText(f.getUserName())) {
            sql.append(" AND created_by_sp_id IN (SELECT id FROM users "
                     + "WHERE LOWER(CONCAT(TRIM(first_name), ' ', TRIM(last_name))) = :uname)");
            params.put("uname", f.getUserName().trim().toLowerCase());
        }
        sql.append(" ORDER BY created_at DESC");

        Query q = em.createNativeQuery(sql.toString());
        params.forEach(q::setParameter);

        List<Map<String, Object>> rows = new ArrayList<>();
        for (Object[] r : (List<Object[]>) q.getResultList()) {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("changeNumber",   r[0]);
            row.put("title",          r[1]);
            row.put("changeType",     r[2]);
            row.put("priority",       r[3]);
            row.put("status",         r[4]);
            row.put("submittedAt",    toLdt(r[5]));
            row.put("decisionAt",     toLdt(r[6]));
            row.put("managerComment", r[7]);
            row.put("revisionCount",  r[8]);
            row.put("createdAt",      toLdt(r[9]));
            rows.add(row);
        }
        return rows;
    }

    private static Object toLdt(Object v) {
        if (v instanceof Timestamp ts) return ts.toLocalDateTime();
        return v;
    }

    // ═══════════════════════════════════════════════════════════════════════
    // PAGING / DTO BUILDERS
    // ═══════════════════════════════════════════════════════════════════════

    private int safePage(ReportFilterDTO f) { return Math.max(0, f.getPage()); }

    private int safeSize(ReportFilterDTO f) {
        int s = f.getSize();
        if (s <= 0) return DEFAULT_PAGE_SIZE;
        return Math.min(s, MAX_PAGE_SIZE);
    }

    /** Pageable whose sort column is guaranteed to exist on the entity (never a 500 on a bad sortBy). */
    private Pageable pageable(Class<?> type, ReportFilterDTO f) {
        String prop = resolveSortProperty(type, f.getSortBy());
        Sort sort = Sort.unsorted();
        if (prop != null) {
            Sort.Direction dir = "asc".equalsIgnoreCase(f.getSortDirection()) ? Sort.Direction.ASC : Sort.Direction.DESC;
            sort = Sort.by(dir, prop);
        }
        return PageRequest.of(safePage(f), safeSize(f), sort);
    }

    private String resolveSortProperty(Class<?> type, String requested) {
        EntityType<?> entity = em.getMetamodel().entity(type);
        Set<String> names = new HashSet<>();
        for (Attribute<?, ?> a : entity.getAttributes()) names.add(a.getName());
        for (String candidate : new String[]{requested, "createdAt", "submittedAt", "startedAt"}) {
            if (candidate != null && names.contains(candidate)) return candidate;
        }
        return null;
    }

    private ReportDTO.Builder fromPage(String type, String title, ReportFilterDTO filter,
                                       Page<?> page, List<Map<String, Object>> rows) {
        return ReportDTO.create()
                .reportType(type)
                .reportTitle(title)
                .generatedAt(LocalDateTime.now())
                .totalRecords(page.getTotalElements())
                .currentPage(page.getNumber())
                .pageSize(page.getSize())
                .totalPages(page.getTotalPages())
                .rows(rows)
                .appliedFilters(filter);
    }

    /** In-memory paging for aggregate reports (one row per group). */
    private ReportDTO.Builder fromList(String type, String title, ReportFilterDTO filter,
                                       List<Map<String, Object>> allRows) {
        int size = safeSize(filter);
        int page = safePage(filter);
        int from = Math.min(page * size, allRows.size());
        int to = Math.min(from + size, allRows.size());
        return ReportDTO.create()
                .reportType(type)
                .reportTitle(title)
                .generatedAt(LocalDateTime.now())
                .totalRecords(allRows.size())
                .currentPage(page)
                .pageSize(size)
                .totalPages(allRows.isEmpty() ? 0 : (int) Math.ceil(allRows.size() / (double) size))
                .rows(new ArrayList<>(allRows.subList(from, to)))
                .appliedFilters(filter);
    }

    // ═══════════════════════════════════════════════════════════════════════
    // SMALL UTILITIES
    // ═══════════════════════════════════════════════════════════════════════

    private void validateDateRange(ReportFilterDTO filter) {
        if (filter.getStartDate() != null && filter.getEndDate() != null
                && filter.getStartDate().isAfter(filter.getEndDate())) {
            throw new InvalidFilterException("startDate", filter.getStartDate(), "startDate must not be after endDate");
        }
    }

    private ReportFilterDTO copyWithoutStatus(ReportFilterDTO f) {
        ReportFilterDTO copy = exportFilter(f);
        copy.setStatus(null);
        copy.setPage(f.getPage());
        copy.setSize(f.getSize());
        return copy;
    }

    private static String label(String v, String fallback) {
        return (v == null || v.isBlank()) ? fallback : v.trim();
    }

    private static long countStatus(List<Ticket> list, Ticket.TicketStatus status) {
        return list.stream().filter(t -> t.getStatus() == status).count();
    }

    private static boolean isResolved(String status) {
        if (status == null) return false;
        String s = status.trim().toLowerCase().replace(' ', '_');
        return s.equals("resolved") || s.equals("closed");
    }

    private static Double averageOf(java.util.stream.Stream<Long> values) {
        OptionalDouble avg = values.filter(Objects::nonNull).mapToLong(Long::longValue).average();
        return avg.isPresent() ? round2(avg.getAsDouble()) : null;
    }

    private static double percent(long part, long whole) {
        return whole <= 0 ? 0.0 : round2(part * 100.0 / whole);
    }

    private static double round2(double v) {
        return Math.round(v * 100.0) / 100.0;
    }

    private static Map<String, Long> outcomeBreakdown(long compliant, long breached) {
        Map<String, Long> m = new LinkedHashMap<>();
        m.put("COMPLIANT", compliant);
        m.put("BREACHED", breached);
        return m;
    }

    /** {"true": n, "false": m} → {"SUCCESS": n, "FAILED": m}. */
    private static Map<String, Long> outcomeMap(Map<String, Long> raw) {
        Map<String, Long> m = new LinkedHashMap<>();
        m.put("SUCCESS", raw.getOrDefault("true", 0L));
        m.put("FAILED",  raw.getOrDefault("false", 0L));
        return m;
    }

    private static List<Map<String, Object>> countRows(Map<String, Long> counts, String keyName) {
        List<Map<String, Object>> out = new ArrayList<>();
        counts.forEach((k, v) -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put(keyName, k);
            m.put("count", v);
            out.add(m);
        });
        return out;
    }

    private static Map<String, Long> sortByCountDesc(Map<String, Long> in) {
        return in.entrySet().stream()
                .sorted(Map.Entry.<String, Long>comparingByValue().reversed())
                .collect(Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue, (a, b) -> a, LinkedHashMap::new));
    }
}
