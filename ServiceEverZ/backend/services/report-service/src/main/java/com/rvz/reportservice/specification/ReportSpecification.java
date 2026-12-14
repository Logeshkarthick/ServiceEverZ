package com.rvz.reportservice.specification;

import com.rvz.reportservice.dto.ReportFilterDTO;
import com.rvz.reportservice.entity.*;
import jakarta.persistence.criteria.*;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

/**
 * JPA {@link Specification} builders for every report data source.
 *
 * <p>Design rules (these are what make each report return its own, correctly filtered records):
 * <ul>
 *   <li>Every filter that is meaningful for an entity is applied by that entity's specification.
 *       A filter that does not apply to an entity (e.g. "priority" on audit logs) is simply ignored.</li>
 *   <li>Text filters (user, category, sub-category, assignee) are <b>exact, case-insensitive</b> matches so
 *       picking "Ramadoss" never returns "Ramadoss Kumar" or someone else's records.</li>
 *   <li>The "Users" filter ({@code userName} / {@code userId}) matches the person wherever they appear on a
 *       record (requester, assignee, approver, author, owner, ...).</li>
 *   <li>The date range is always applied to the entity's own business timestamp.</li>
 * </ul>
 */
public final class ReportSpecification {

    private ReportSpecification() { /* utility class */ }

    /** How draft tickets are treated by a ticket specification. */
    public enum DraftMode { EXCLUDE, ONLY, ANY }

    // ═══════════════════════════════════════════════════════════════════════
    // Small helpers
    // ═══════════════════════════════════════════════════════════════════════

    private static String norm(String s) {
        return s == null ? null : s.trim().toLowerCase();
    }

    /** "In Progress", "in_progress" and "IN_PROGRESS" all normalise to "in_progress". */
    private static String normStatus(String s) {
        return s == null ? null : s.trim().toLowerCase().replace(' ', '_');
    }

    private static Predicate eqText(CriteriaBuilder cb, Expression<String> expr, String value) {
        return cb.equal(cb.lower(cb.trim(expr)), norm(value));
    }

    private static Predicate eqStatusText(CriteriaBuilder cb, Expression<String> expr, String value) {
        Expression<String> normalised = cb.lower(
                cb.function("replace", String.class, cb.trim(expr), cb.literal(" "), cb.literal("_")));
        return cb.equal(normalised, normStatus(value));
    }

    private static Predicate likeText(CriteriaBuilder cb, Expression<String> expr, String keyword) {
        return cb.like(cb.lower(expr), "%" + keyword.trim().toLowerCase() + "%");
    }

    private static void dateRange(List<Predicate> ps, CriteriaBuilder cb,
                                  Expression<LocalDateTime> path, ReportFilterDTO f) {
        if (f.getStartDate() != null) {
            ps.add(cb.greaterThanOrEqualTo(path, f.getStartDate().atStartOfDay()));
        }
        if (f.getEndDate() != null) {
            ps.add(cb.lessThanOrEqualTo(path, f.getEndDate().atTime(LocalTime.MAX)));
        }
    }

    private static Predicate and(CriteriaBuilder cb, List<Predicate> ps) {
        return cb.and(ps.toArray(new Predicate[0]));
    }

    /**
     * Adds the "Users" filter: (any of the name columns equals the selected name) OR
     * (any of the id columns equals the selected id).
     */
    private static void userFilter(List<Predicate> ps, CriteriaBuilder cb, ReportFilterDTO f,
                                   List<Predicate> extraNameMatches,
                                   List<Predicate> extraIdMatches) {
        List<Predicate> ors = new ArrayList<>();
        if (StringUtils.hasText(f.getUserName())) ors.addAll(extraNameMatches);
        if (f.getUserId() != null)                ors.addAll(extraIdMatches);
        if (!ors.isEmpty()) ps.add(cb.or(ors.toArray(new Predicate[0])));
    }

    // ═══════════════════════════════════════════════════════════════════════
    // TICKETS
    // ═══════════════════════════════════════════════════════════════════════

    public static Specification<Ticket> ticketFilter(ReportFilterDTO f) {
        return ticketFilter(f, DraftMode.EXCLUDE);
    }

    public static Specification<Ticket> ticketFilter(ReportFilterDTO f, DraftMode draftMode) {
        return (root, query, cb) -> {
            List<Predicate> ps = new ArrayList<>();

            // Draft handling – normal reports never count drafts; the Draft report lists only drafts.
            Path<Boolean> draft = root.get("draft");
            if (draftMode == DraftMode.EXCLUDE) {
                ps.add(cb.or(cb.isNull(draft), cb.isFalse(draft)));
            } else if (draftMode == DraftMode.ONLY) {
                ps.add(cb.isTrue(draft));
            }

            dateRange(ps, cb, root.get("createdAt"), f);

            if (StringUtils.hasText(f.getSearchKeyword())) {
                String kw = f.getSearchKeyword();
                ps.add(cb.or(
                        likeText(cb, root.get("ticketNumber"), kw),
                        likeText(cb, root.get("subject"), kw),
                        likeText(cb, root.get("requesterName"), kw),
                        likeText(cb, root.get("assigneeName"), kw),
                        likeText(cb, root.get("categoryName"), kw)));
            }

            if (StringUtils.hasText(f.getStatus())) {
                try {
                    ps.add(cb.equal(root.get("status"),
                            Ticket.TicketStatus.valueOf(normStatus(f.getStatus()).toUpperCase())));
                } catch (IllegalArgumentException e) {
                    ps.add(cb.disjunction());   // unknown status for tickets → no rows (not "all rows")
                }
            }
            if (StringUtils.hasText(f.getPriority())) {
                try {
                    ps.add(cb.equal(root.get("priority"),
                            Ticket.TicketPriority.valueOf(f.getPriority().trim().toUpperCase())));
                } catch (IllegalArgumentException e) {
                    ps.add(cb.disjunction());
                }
            }

            if (StringUtils.hasText(f.getCategoryName()))    ps.add(eqText(cb, root.get("categoryName"), f.getCategoryName()));
            if (StringUtils.hasText(f.getSubCategoryName())) ps.add(eqText(cb, root.get("subCategoryName"), f.getSubCategoryName()));
            if (StringUtils.hasText(f.getAssigneeName()))    ps.add(eqText(cb, root.get("assigneeName"), f.getAssigneeName()));
            if (f.getAssigneeId() != null)                   ps.add(cb.equal(root.get("assigneeId"), f.getAssigneeId()));
            if (f.getProjectId() != null)                    ps.add(cb.equal(root.get("projectId"), f.getProjectId()));
            if (StringUtils.hasText(f.getLocation()))        ps.add(likeText(cb, root.get("location"), f.getLocation()));
            if (f.getSlaBreached() != null)                  ps.add(cb.equal(root.get("slaBreached"), f.getSlaBreached()));

            // "Users" filter: the person raised the ticket OR is the one it is assigned to.
            List<Predicate> names = new ArrayList<>();
            List<Predicate> ids = new ArrayList<>();
            if (StringUtils.hasText(f.getUserName())) {
                names.add(eqText(cb, root.get("requesterName"), f.getUserName()));
                names.add(eqText(cb, root.get("assigneeName"), f.getUserName()));
            }
            if (f.getUserId() != null) {
                ids.add(cb.equal(root.get("userId"), f.getUserId()));
                ids.add(cb.equal(root.get("assigneeId"), f.getUserId()));
            }
            userFilter(ps, cb, f, names, ids);

            return and(cb, ps);
        };
    }

    public static Specification<Ticket> ticketStatusIn(Collection<Ticket.TicketStatus> statuses) {
        return (root, query, cb) -> root.get("status").in(statuses);
    }

    public static Specification<Ticket> ticketAssigned() {
        return (root, query, cb) -> cb.and(cb.isNotNull(root.get("assigneeName")),
                cb.notEqual(cb.trim(root.<String>get("assigneeName")), ""));
    }

    public static Specification<Ticket> ticketHasItem() {
        return (root, query, cb) -> cb.and(cb.isNotNull(root.get("itemName")),
                cb.notEqual(cb.trim(root.<String>get("itemName")), ""));
    }

    public static Specification<Ticket> reopenedTickets() {
        return (root, query, cb) -> cb.or(
                cb.equal(root.get("status"), Ticket.TicketStatus.REOPENED),
                cb.greaterThan(root.<Integer>get("reopenedCount"), 0));
    }

    // ═══════════════════════════════════════════════════════════════════════
    // SLA
    // ═══════════════════════════════════════════════════════════════════════

    public static Specification<SLA> slaFilter(ReportFilterDTO f) {
        return (root, query, cb) -> {
            List<Predicate> ps = new ArrayList<>();
            dateRange(ps, cb, root.get("startedAt"), f);

            if (StringUtils.hasText(f.getSearchKeyword())) {
                String kw = f.getSearchKeyword();
                ps.add(cb.or(
                        likeText(cb, root.get("ticketNumber"), kw),
                        likeText(cb, root.get("assigneeName"), kw),
                        likeText(cb, root.get("categoryName"), kw)));
            }
            if (StringUtils.hasText(f.getStatus()))       ps.add(eqStatusText(cb, root.get("status"), f.getStatus()));
            if (StringUtils.hasText(f.getPriority()))     ps.add(eqText(cb, root.get("priority"), f.getPriority()));
            if (StringUtils.hasText(f.getCategoryName())) ps.add(eqText(cb, root.get("categoryName"), f.getCategoryName()));
            if (StringUtils.hasText(f.getAssigneeName())) ps.add(eqText(cb, root.get("assigneeName"), f.getAssigneeName()));
            if (f.getAssigneeId() != null)                ps.add(cb.equal(root.get("assigneeId"), f.getAssigneeId()));
            if (f.getSlaBreached() != null)               ps.add(cb.equal(root.get("breached"), f.getSlaBreached()));

            List<Predicate> names = new ArrayList<>();
            List<Predicate> ids = new ArrayList<>();
            if (StringUtils.hasText(f.getUserName())) names.add(eqText(cb, root.get("assigneeName"), f.getUserName()));
            if (f.getUserId() != null)                ids.add(cb.equal(root.get("assigneeId"), f.getUserId()));
            userFilter(ps, cb, f, names, ids);

            return and(cb, ps);
        };
    }

    public static Specification<SLA> slaBreachedOnly() {
        return (root, query, cb) -> cb.isTrue(root.get("breached"));
    }

    // ═══════════════════════════════════════════════════════════════════════
    // CSAT / FEEDBACK
    // ═══════════════════════════════════════════════════════════════════════

    public static Specification<Feedback> feedbackFilter(ReportFilterDTO f) {
        return (root, query, cb) -> {
            List<Predicate> ps = new ArrayList<>();
            dateRange(ps, cb, root.get("submittedAt"), f);

            if (f.getMinRating() != null) ps.add(cb.greaterThanOrEqualTo(root.<Integer>get("rating"), f.getMinRating()));
            if (f.getMaxRating() != null) ps.add(cb.lessThanOrEqualTo(root.<Integer>get("rating"), f.getMaxRating()));

            if (StringUtils.hasText(f.getSearchKeyword())) {
                String kw = f.getSearchKeyword();
                ps.add(cb.or(
                        likeText(cb, root.get("ticketNumber"), kw),
                        likeText(cb, root.get("resolvedByName"), kw),
                        likeText(cb, root.get("categoryName"), kw)));
            }
            if (StringUtils.hasText(f.getCategoryName())) ps.add(eqText(cb, root.get("categoryName"), f.getCategoryName()));
            if (StringUtils.hasText(f.getAssigneeName())) ps.add(eqText(cb, root.get("resolvedByName"), f.getAssigneeName()));
            if (f.getAssigneeId() != null)                ps.add(cb.equal(root.get("resolvedById"), f.getAssigneeId()));

            // Anonymous surveys must never be traceable to a person through the "Users" filter.
            Predicate notAnonymous = cb.isFalse(root.get("anonymous"));
            List<Predicate> names = new ArrayList<>();
            List<Predicate> ids = new ArrayList<>();
            if (StringUtils.hasText(f.getUserName())) {
                names.add(cb.and(notAnonymous, eqText(cb, root.get("requesterName"), f.getUserName())));
                names.add(eqText(cb, root.get("resolvedByName"), f.getUserName()));
            }
            if (f.getUserId() != null) {
                ids.add(cb.and(notAnonymous, cb.equal(root.get("requesterUserId"), f.getUserId())));
                ids.add(cb.equal(root.get("resolvedById"), f.getUserId()));
            }
            userFilter(ps, cb, f, names, ids);

            return and(cb, ps);
        };
    }

    // ═══════════════════════════════════════════════════════════════════════
    // AUDIT
    // ═══════════════════════════════════════════════════════════════════════

    public static Specification<Audit> auditFilter(ReportFilterDTO f) {
        return (root, query, cb) -> {
            List<Predicate> ps = new ArrayList<>();
            dateRange(ps, cb, root.get("createdAt"), f);

            if (StringUtils.hasText(f.getSearchKeyword())) {
                String kw = f.getSearchKeyword();
                ps.add(cb.or(
                        likeText(cb, root.get("action"), kw),
                        likeText(cb, root.get("entityReference"), kw),
                        likeText(cb, root.get("performedBy"), kw),
                        likeText(cb, root.get("module"), kw)));
            }
            if (StringUtils.hasText(f.getStatus())) {
                String st = normStatus(f.getStatus());
                if (st.equals("success") || st.equals("succeeded") || st.equals("true")) {
                    ps.add(cb.isTrue(root.get("success")));
                } else if (st.equals("failed") || st.equals("failure") || st.equals("false")) {
                    ps.add(cb.isFalse(root.get("success")));
                }
            }

            List<Predicate> names = new ArrayList<>();
            List<Predicate> ids = new ArrayList<>();
            if (StringUtils.hasText(f.getUserName())) names.add(eqText(cb, root.get("performedBy"), f.getUserName()));
            if (f.getUserId() != null)                ids.add(cb.equal(root.get("performedById"), f.getUserId()));
            userFilter(ps, cb, f, names, ids);

            return and(cb, ps);
        };
    }

    /** Audit rows whose action / module / entity type / details contain any of the given keywords. */
    public static Specification<Audit> auditMentionsAny(String... keywords) {
        return (root, query, cb) -> {
            List<Predicate> ors = new ArrayList<>();
            for (String kw : keywords) {
                ors.add(likeText(cb, root.get("action"), kw));
                ors.add(likeText(cb, root.get("module"), kw));
                ors.add(likeText(cb, root.get("entityType"), kw));
            }
            return cb.or(ors.toArray(new Predicate[0]));
        };
    }

    /** Audit rows whose <b>action</b> contains any of the given keywords. */
    public static Specification<Audit> auditActionAny(String... keywords) {
        return (root, query, cb) -> {
            List<Predicate> ors = new ArrayList<>();
            for (String kw : keywords) ors.add(likeText(cb, root.get("action"), kw));
            return cb.or(ors.toArray(new Predicate[0]));
        };
    }

    public static Specification<Audit> auditFailedOnly() {
        return (root, query, cb) -> cb.isFalse(root.get("success"));
    }

    // ═══════════════════════════════════════════════════════════════════════
    // INCIDENTS
    // ═══════════════════════════════════════════════════════════════════════

    public static Specification<Incident> incidentFilter(ReportFilterDTO f) {
        return (root, query, cb) -> {
            List<Predicate> ps = new ArrayList<>();
            dateRange(ps, cb, root.get("createdAt"), f);

            if (StringUtils.hasText(f.getSearchKeyword())) {
                String kw = f.getSearchKeyword();
                ps.add(cb.or(
                        likeText(cb, root.get("ticketNumber"), kw),
                        likeText(cb, root.get("subject"), kw),
                        likeText(cb, root.get("requesterName"), kw),
                        likeText(cb, root.get("assignedToName"), kw),
                        likeText(cb, root.get("categoryName"), kw)));
            }
            if (StringUtils.hasText(f.getStatus()))          ps.add(eqStatusText(cb, root.get("status"), f.getStatus()));
            if (StringUtils.hasText(f.getPriority()))        ps.add(eqText(cb, root.get("priority"), f.getPriority()));
            if (StringUtils.hasText(f.getCategoryName()))    ps.add(eqText(cb, root.get("categoryName"), f.getCategoryName()));
            if (StringUtils.hasText(f.getSubCategoryName())) ps.add(eqText(cb, root.get("subCategoryName"), f.getSubCategoryName()));
            if (StringUtils.hasText(f.getAssigneeName()))    ps.add(eqText(cb, root.get("assignedToName"), f.getAssigneeName()));
            if (f.getAssigneeId() != null)                   ps.add(cb.equal(root.get("assignedTo"), f.getAssigneeId()));
            if (StringUtils.hasText(f.getIncidentSource()))  ps.add(eqText(cb, root.get("source"), f.getIncidentSource()));

            List<Predicate> names = new ArrayList<>();
            List<Predicate> ids = new ArrayList<>();
            if (StringUtils.hasText(f.getUserName())) {
                names.add(eqText(cb, root.get("requesterName"), f.getUserName()));
                names.add(eqText(cb, root.get("assignedToName"), f.getUserName()));
            }
            if (f.getUserId() != null) {
                ids.add(cb.equal(root.get("userId"), f.getUserId()));
                ids.add(cb.equal(root.get("assignedTo"), f.getUserId()));
            }
            userFilter(ps, cb, f, names, ids);

            return and(cb, ps);
        };
    }

    public static Specification<Incident> incidentHasResolutionNotes() {
        return (root, query, cb) -> cb.and(cb.isNotNull(root.get("resolutionNotes")),
                cb.notEqual(cb.trim(root.<String>get("resolutionNotes")), ""));
    }

    // ═══════════════════════════════════════════════════════════════════════
    // APPROVALS  (linked to tickets through ticketId)
    // ═══════════════════════════════════════════════════════════════════════

    public static Specification<Approval> approvalFilter(ReportFilterDTO f) {
        return (root, query, cb) -> {
            List<Predicate> ps = new ArrayList<>();
            dateRange(ps, cb, root.get("createdAt"), f);

            if (StringUtils.hasText(f.getSearchKeyword())) {
                String kw = f.getSearchKeyword();
                ps.add(cb.or(
                        likeText(cb, root.get("ticketNumber"), kw),
                        likeText(cb, root.get("l1ApproverName"), kw),
                        likeText(cb, root.get("l2ApproverName"), kw),
                        likeText(cb, root.get("resourceOwnerName"), kw)));
            }
            if (StringUtils.hasText(f.getStatus())) {
                ps.add(eqStatusText(cb, root.get("overallStatus"), f.getStatus()));
            }
            if (StringUtils.hasText(f.getApprovalStatus())) {
                ps.add(eqStatusText(cb, root.get("overallStatus"), f.getApprovalStatus()));
            }

            // Category / priority live on the ticket – resolve them with a sub-query.
            boolean needsTicket = StringUtils.hasText(f.getCategoryName())
                    || StringUtils.hasText(f.getPriority())
                    || StringUtils.hasText(f.getSubCategoryName())
                    || StringUtils.hasText(f.getUserName())
                    || f.getUserId() != null;
            Subquery<Long> ticketSub = null;
            Root<Ticket> t = null;
            List<Predicate> ticketPs = new ArrayList<>();
            if (needsTicket && query != null) {
                ticketSub = query.subquery(Long.class);
                t = ticketSub.from(Ticket.class);
                ticketPs.add(cb.equal(t.get("ticketId"), root.get("ticketId")));
                if (StringUtils.hasText(f.getCategoryName()))    ticketPs.add(eqText(cb, t.get("categoryName"), f.getCategoryName()));
                if (StringUtils.hasText(f.getSubCategoryName())) ticketPs.add(eqText(cb, t.get("subCategoryName"), f.getSubCategoryName()));
                if (StringUtils.hasText(f.getPriority())) {
                    try {
                        ticketPs.add(cb.equal(t.get("priority"),
                                Ticket.TicketPriority.valueOf(f.getPriority().trim().toUpperCase())));
                    } catch (IllegalArgumentException e) {
                        ticketPs.add(cb.disjunction());
                    }
                }
            }

            // "Users" filter: approver at any level, resource owner, or requester/assignee of the ticket.
            List<Predicate> names = new ArrayList<>();
            List<Predicate> ids = new ArrayList<>();
            if (StringUtils.hasText(f.getUserName())) {
                names.add(eqText(cb, root.get("l1ApproverName"), f.getUserName()));
                names.add(eqText(cb, root.get("l2ApproverName"), f.getUserName()));
                names.add(eqText(cb, root.get("resourceOwnerName"), f.getUserName()));
                if (query != null) {
                    Subquery<Long> us = query.subquery(Long.class);
                    Root<Ticket> ut = us.from(Ticket.class);
                    us.select(ut.get("ticketId")).where(
                            cb.equal(ut.get("ticketId"), root.get("ticketId")),
                            cb.or(eqText(cb, ut.get("requesterName"), f.getUserName()),
                                  eqText(cb, ut.get("assigneeName"), f.getUserName())));
                    names.add(cb.exists(us));
                }
            }
            if (f.getUserId() != null) {
                String id = String.valueOf(f.getUserId());
                ids.add(cb.equal(root.get("l1ApproverId"), id));
                ids.add(cb.equal(root.get("l2ApproverId"), id));
                ids.add(cb.equal(root.get("resourceOwnerId"), id));
                if (query != null) {
                    Subquery<Long> us = query.subquery(Long.class);
                    Root<Ticket> ut = us.from(Ticket.class);
                    us.select(ut.get("ticketId")).where(
                            cb.equal(ut.get("ticketId"), root.get("ticketId")),
                            cb.or(cb.equal(ut.get("userId"), f.getUserId()),
                                  cb.equal(ut.get("assigneeId"), f.getUserId())));
                    ids.add(cb.exists(us));
                }
            }
            userFilter(ps, cb, f, names, ids);

            if (ticketSub != null && ticketPs.size() > 1) {
                ticketSub.select(t.get("ticketId")).where(ticketPs.toArray(new Predicate[0]));
                ps.add(cb.exists(ticketSub));
            }

            return and(cb, ps);
        };
    }

    public static Specification<Approval> approvalStatusIn(String... statuses) {
        return (root, query, cb) -> {
            List<Predicate> ors = new ArrayList<>();
            for (String s : statuses) ors.add(eqStatusText(cb, root.get("overallStatus"), s));
            return cb.or(ors.toArray(new Predicate[0]));
        };
    }

    // ═══════════════════════════════════════════════════════════════════════
    // PROJECTS
    // ═══════════════════════════════════════════════════════════════════════

    public static Specification<Project> projectFilter(ReportFilterDTO f) {
        return (root, query, cb) -> {
            List<Predicate> ps = new ArrayList<>();
            dateRange(ps, cb, root.get("createdAt"), f);

            if (StringUtils.hasText(f.getSearchKeyword())) {
                String kw = f.getSearchKeyword();
                ps.add(cb.or(
                        likeText(cb, root.get("projectName"), kw),
                        likeText(cb, root.get("projectCode"), kw),
                        likeText(cb, root.get("ownerName"), kw)));
            }
            if (StringUtils.hasText(f.getStatus())) {
                try {
                    ps.add(cb.equal(root.get("status"),
                            Project.ProjectStatus.valueOf(normStatus(f.getStatus()).toUpperCase())));
                } catch (IllegalArgumentException e) {
                    ps.add(cb.disjunction());
                }
            }
            if (f.getProjectId() != null) ps.add(cb.equal(root.get("projectId"), f.getProjectId()));

            List<Predicate> names = new ArrayList<>();
            List<Predicate> ids = new ArrayList<>();
            if (StringUtils.hasText(f.getUserName())) {
                names.add(eqText(cb, root.get("ownerName"), f.getUserName()));
                if (query != null) {
                    Subquery<Long> sq = query.subquery(Long.class);
                    Root<Project> pr = sq.from(Project.class);
                    Join<Project, User> m = pr.join("members");
                    Expression<String> full = cb.lower(cb.concat(cb.concat(cb.trim(m.<String>get("firstName")), " "),
                            cb.trim(m.<String>get("lastName"))));
                    sq.select(pr.get("projectId")).where(
                            cb.equal(pr.get("projectId"), root.get("projectId")),
                            cb.equal(full, norm(f.getUserName())));
                    names.add(cb.exists(sq));
                }
            }
            if (f.getUserId() != null) {
                ids.add(cb.equal(root.get("ownerId"), f.getUserId()));
                if (query != null) {
                    Subquery<Long> sq = query.subquery(Long.class);
                    Root<Project> pr = sq.from(Project.class);
                    Join<Project, User> m = pr.join("members");
                    sq.select(pr.get("projectId")).where(
                            cb.equal(pr.get("projectId"), root.get("projectId")),
                            cb.equal(m.get("id"), f.getUserId()));
                    ids.add(cb.exists(sq));
                }
            }
            userFilter(ps, cb, f, names, ids);

            return and(cb, ps);
        };
    }

    // ═══════════════════════════════════════════════════════════════════════
    // USERS
    // ═══════════════════════════════════════════════════════════════════════

    public static Specification<User> userAccountFilter(ReportFilterDTO f) {
        return (root, query, cb) -> {
            List<Predicate> ps = new ArrayList<>();
            dateRange(ps, cb, root.get("createdAt"), f);

            if (StringUtils.hasText(f.getSearchKeyword())) {
                String kw = f.getSearchKeyword();
                ps.add(cb.or(
                        likeText(cb, root.get("firstName"), kw),
                        likeText(cb, root.get("lastName"), kw),
                        likeText(cb, root.get("email"), kw),
                        likeText(cb, root.get("department"), kw),
                        likeText(cb, root.get("role"), kw)));
            }
            if (StringUtils.hasText(f.getStatus())) {
                try {
                    ps.add(cb.equal(root.get("status"),
                            User.UserStatus.valueOf(normStatus(f.getStatus()).toUpperCase())));
                } catch (IllegalArgumentException e) {
                    ps.add(cb.disjunction());
                }
            }
            if (StringUtils.hasText(f.getDepartment())) ps.add(eqText(cb, root.get("department"), f.getDepartment()));
            if (StringUtils.hasText(f.getLocation()))   ps.add(likeText(cb, root.get("location"), f.getLocation()));

            if (StringUtils.hasText(f.getUserName())) {
                Expression<String> full = cb.lower(cb.concat(cb.concat(cb.trim(root.<String>get("firstName")), " "),
                        cb.trim(root.<String>get("lastName"))));
                ps.add(cb.equal(full, norm(f.getUserName())));
            }
            if (f.getUserId() != null) ps.add(cb.equal(root.get("id"), f.getUserId()));

            return and(cb, ps);
        };
    }

    public static Specification<User> userHasLocation() {
        return (root, query, cb) -> cb.and(cb.isNotNull(root.get("location")),
                cb.notEqual(cb.trim(root.<String>get("location")), ""));
    }

    // ═══════════════════════════════════════════════════════════════════════
    // KNOWLEDGE BASE
    // ═══════════════════════════════════════════════════════════════════════

    public static Specification<KnowledgeBase> kbFilter(ReportFilterDTO f) {
        return (root, query, cb) -> {
            List<Predicate> ps = new ArrayList<>();
            dateRange(ps, cb, root.get("createdAt"), f);

            if (StringUtils.hasText(f.getSearchKeyword())) {
                String kw = f.getSearchKeyword();
                ps.add(cb.or(
                        likeText(cb, root.get("title"), kw),
                        likeText(cb, root.get("category"), kw),
                        likeText(cb, root.get("authorName"), kw)));
            }
            if (StringUtils.hasText(f.getStatus())) {
                try {
                    ps.add(cb.equal(root.get("status"),
                            KnowledgeBase.KBStatus.valueOf(normStatus(f.getStatus()).toUpperCase())));
                } catch (IllegalArgumentException e) {
                    ps.add(cb.disjunction());
                }
            }
            if (StringUtils.hasText(f.getCategoryName()))    ps.add(eqText(cb, root.get("category"), f.getCategoryName()));
            if (StringUtils.hasText(f.getSubCategoryName())) ps.add(eqText(cb, root.get("subCategory"), f.getSubCategoryName()));

            List<Predicate> names = new ArrayList<>();
            List<Predicate> ids = new ArrayList<>();
            if (StringUtils.hasText(f.getUserName())) {
                names.add(eqText(cb, root.get("authorName"), f.getUserName()));
                names.add(eqText(cb, root.get("reviewerName"), f.getUserName()));
            }
            if (f.getUserId() != null) {
                ids.add(cb.equal(root.get("authorId"), f.getUserId()));
                ids.add(cb.equal(root.get("reviewerId"), f.getUserId()));
            }
            userFilter(ps, cb, f, names, ids);

            return and(cb, ps);
        };
    }
}
