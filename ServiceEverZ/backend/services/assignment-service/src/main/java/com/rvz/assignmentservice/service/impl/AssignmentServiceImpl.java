 
package com.rvz.assignmentservice.service.impl;
 
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.rvz.assignmentservice.client.MasterDataClient;
import com.rvz.assignmentservice.client.SlaClient;
import com.rvz.assignmentservice.client.TicketClient;
import com.rvz.assignmentservice.config.AssignmentConstants;
import com.rvz.assignmentservice.config.AssignmentMapper;
import com.rvz.assignmentservice.dto.request.AcknowledgeRequest;
import com.rvz.assignmentservice.dto.request.TriggerAssignmentRequest;
import com.rvz.assignmentservice.dto.response.AssignmentResponse;
import com.rvz.assignmentservice.entity.SupportPersonnelCapacity;
import com.rvz.assignmentservice.entity.TicketAssignment;
import com.rvz.assignmentservice.event.EmailEventType;
import com.rvz.assignmentservice.exception.AssignmentException;
import com.rvz.assignmentservice.exception.ResourceNotFoundException;
import com.rvz.assignmentservice.kafka.EmailEventProducer;
import com.rvz.assignmentservice.repository.SupportPersonnelCapacityRepository;
import com.rvz.assignmentservice.repository.TicketAssignmentRepository;
import com.rvz.assignmentservice.rules.AssignmentDecisionService;
import com.rvz.assignmentservice.rules.AssignmentStatusFacts;
import com.rvz.assignmentservice.service.AssignmentService;
import com.rvz.assignmentservice.solver.PlanningTicket;
import com.rvz.assignmentservice.solver.Technician;
import com.rvz.assignmentservice.solver.TechnicianSelectionService;
 
@Service
@Transactional
public class AssignmentServiceImpl implements AssignmentService {
 
    private static final Logger log = LoggerFactory.getLogger(AssignmentServiceImpl.class);
 
    private final TicketAssignmentRepository          ticketRepo;
    private final SupportPersonnelCapacityRepository  capacityRepo;
    private final AssignmentMapper                    mapper;
    private final EmailEventProducer                  emailEventProducer;
    private final MasterDataClient                    masterDataClient;
    private final TicketClient                        ticketClient;
    private final com.rvz.assignmentservice.client.SupportResourceClient supportResourceClient;
    private final AssignmentDecisionService decisionService;
    private final TechnicianSelectionService technicianSelectionService;
    private final SlaClient slaClient;
 
    @Value("${itsm.manager.user.id:0}")
    private Long itsmManagerUserId;

    // Use case #8 fallback SLA windows (minutes), applied only when a ticket
    // has no responseTimeHours set. Mirrors the priority buckets already
    // used elsewhere in this service (HIGH/MEDIUM/LOW).
    private static final long SLA_DEFAULT_HIGH_MINUTES   = 60;
    private static final long SLA_DEFAULT_MEDIUM_MINUTES = 240;
    private static final long SLA_DEFAULT_LOW_MINUTES    = 480;
 
    public AssignmentServiceImpl(TicketAssignmentRepository ticketRepo,
                                  SupportPersonnelCapacityRepository capacityRepo,
                                  AssignmentMapper mapper,
                                  EmailEventProducer emailEventProducer,
                                  MasterDataClient masterDataClient,
                                  TicketClient ticketClient,
                                  com.rvz.assignmentservice.client.SupportResourceClient supportResourceClient,
                                  AssignmentDecisionService decisionService,
                                  TechnicianSelectionService technicianSelectionService,
                                  SlaClient slaClient) {
        this.ticketRepo            = ticketRepo;
        this.capacityRepo          = capacityRepo;
        this.mapper                = mapper;
        this.emailEventProducer    = emailEventProducer;
        this.masterDataClient      = masterDataClient;
        this.ticketClient          = ticketClient;
        this.supportResourceClient = supportResourceClient;
        this.decisionService       = decisionService;
        this.technicianSelectionService = technicianSelectionService;
        this.slaClient              = slaClient;
    }
 
    // ── Round-Robin selection ────────────────────────────────────────────────
    private SupportPersonnelCapacity selectNextPerson(
            List<SupportPersonnelCapacity> activePersonnel,
            Long excludePersonId) {
 
        List<TicketAssignment> allActive = ticketRepo.findAll().stream()
                .filter(a -> AssignmentConstants.STATUS_ASSIGNED.equals(a.getStatus())
                          || AssignmentConstants.STATUS_OPEN.equals(a.getStatus()))
                .collect(Collectors.toList());
 
        Map<Long, Long> countMap = allActive.stream()
                .collect(Collectors.groupingBy(TicketAssignment::getSupportPersonId, Collectors.counting()));
 
        Map<Long, LocalDateTime> lastAssigned = ticketRepo.findAll().stream()
                .filter(a -> a.getAssignedAt() != null)
                .collect(Collectors.toMap(
                        TicketAssignment::getSupportPersonId,
                        TicketAssignment::getAssignedAt,
                        (existing, replacement) -> replacement.isAfter(existing) ? replacement : existing
                ));
 
        return activePersonnel.stream()
                .filter(p -> excludePersonId == null || !p.getSupportPersonId().equals(excludePersonId))
                .min(Comparator
                        .comparingLong((SupportPersonnelCapacity p) ->
                                countMap.getOrDefault(p.getSupportPersonId(), 0L))
                        .thenComparing(p -> lastAssigned.getOrDefault(
                                p.getSupportPersonId(),
                                LocalDateTime.MIN))
                )
                .orElseThrow(() -> new AssignmentException("No eligible support personnel found"));
    }

    // ── TimeFold technician selection (#6 auto-assign, #7 batch, #8 SLA) ────
    // Replaces selectNextPerson() on the auto-assignment and reassignment-
    // timeout paths above. selectNextPerson() itself is left untouched and
    // still used nowhere else in this file, kept only as a reference for the
    // plain "least active tickets" rule it implements — TimeFold's
    // balanceWorkload constraint is behavior-equivalent for a single ticket
    // and strictly better once more than one ticket is being solved jointly.

    /** Same active-ticket count query selectNextPerson() uses, exposed for reuse. */
    private Map<Long, Long> computeActiveTicketCounts() {
        return ticketRepo.findAll().stream()
                .filter(a -> AssignmentConstants.STATUS_ASSIGNED.equals(a.getStatus())
                          || AssignmentConstants.STATUS_OPEN.equals(a.getStatus()))
                .collect(Collectors.groupingBy(TicketAssignment::getSupportPersonId, Collectors.counting()));
    }

    /** Builds the TimeFold technician fact list from eligible active personnel. */
    private List<Technician> buildTechnicianFacts(List<SupportPersonnelCapacity> eligible, Long excludePersonId) {
        Map<Long, Long> countMap = computeActiveTicketCounts();
        List<Technician> technicians = new ArrayList<>();
        for (SupportPersonnelCapacity p : eligible) {
            if (excludePersonId != null && p.getSupportPersonId().equals(excludePersonId)) {
                continue;
            }
            int workload = countMap.getOrDefault(p.getSupportPersonId(), 0L).intValue();
            technicians.add(new Technician(p.getSupportPersonId(), p.getSupportPersonName(), workload));
        }
        return technicians;
    }

    /** Looks up an eligible SupportPersonnelCapacity by id after the solver picks a Technician. */
    private SupportPersonnelCapacity findEligibleById(List<SupportPersonnelCapacity> eligible, Long supportPersonId) {
        return eligible.stream()
                .filter(p -> p.getSupportPersonId().equals(supportPersonId))
                .findFirst()
                .orElseThrow(() -> new AssignmentException(
                        "Solver selected supportPersonId=" + supportPersonId + " not found among eligible personnel"));
    }

    // ── Use case #8: SLA-aware prioritization ────────────────────────────────

    /**
     * Sizes the SLA window in minutes from responseTimeHours (hours → minutes);
     * falls back to priority defaults only when responseTimeHours is missing.
     */
    private long resolveSlaMinutes(Double responseTimeHours, String priority) {
        if (responseTimeHours != null && responseTimeHours > 0) {
            return Math.round(responseTimeHours * 60);
        }
        String p = priority != null ? priority.toUpperCase() : "MEDIUM";
        return switch (p) {
            case "HIGH" -> SLA_DEFAULT_HIGH_MINUTES;
            case "LOW"  -> SLA_DEFAULT_LOW_MINUTES;
            default     -> SLA_DEFAULT_MEDIUM_MINUTES;
        };
    }

    /**
     * Ensures a ticket's SLA clock is running (starting it if absent — never
     * resetting one already in progress), then returns minutes remaining to
     * dueAt as urgency input for the solver. Non-fatal: on any sla-service
     * failure, returns a neutral value so auto-assignment is never blocked by
     * a downstream outage.
     */
    @SuppressWarnings("unchecked")
    private double ensureSlaStartedAndGetMinutesRemaining(Long ticketId, Double responseTimeHours, String priority) {
        try {
            Map<String, Object> dueAtSource;
            try {
                Map<String, Object> existing = slaClient.getSla(ticketId);
                dueAtSource = (Map<String, Object>) existing.get("data");
            } catch (Exception notStartedYet) {
                Map<String, Object> body = new HashMap<>();
                body.put("ticketId", ticketId);
                body.put("slaMinutes", resolveSlaMinutes(responseTimeHours, priority));
                Map<String, Object> started = slaClient.startSla(body);
                dueAtSource = (Map<String, Object>) started.get("data");
                log.info("SLA started for ticketId={} slaMinutes={}", ticketId,
                        resolveSlaMinutes(responseTimeHours, priority));
            }

            Object dueAtRaw = dueAtSource != null ? dueAtSource.get("dueAt") : null;
            if (dueAtRaw == null) {
                return Double.MAX_VALUE; // no signal — treat as not urgent
            }
            LocalDateTime dueAt = LocalDateTime.parse(dueAtRaw.toString());
            return Duration.between(LocalDateTime.now(), dueAt).toMinutes();
        } catch (Exception e) {
            log.warn("[SLA] Could not resolve SLA minutes remaining for ticketId={}: {}", ticketId, e.getMessage());
            return Double.MAX_VALUE; // sla-service unavailable — don't let urgency block assignment
        }
    }
 
    // ── triggerAssignment ────────────────────────────────────────────────────
    @Override
    public AssignmentResponse triggerAssignment(TriggerAssignmentRequest request) {
        log.info("Triggering assignment for ticketId={}", request.getTicketId());
 
        List<SupportPersonnelCapacity> active = capacityRepo.findByActiveTrue();
        if (active.isEmpty()) {
            throw new AssignmentException("No active support personnel available");
        }

        SupportPersonnelCapacity selected;
        boolean isManual = request.getSupportPersonId() != null;

        if (isManual) {
            selected = active.stream()
                    .filter(p -> p.getSupportPersonId().equals(request.getSupportPersonId()))
                    .findFirst()
                    .orElseThrow(() -> new AssignmentException(
                            "Support person " + request.getSupportPersonId() + " not found or inactive"));
            log.info("Manual assignment: ticketId={} → personId={} ({})",
                    request.getTicketId(), selected.getSupportPersonId(), selected.getSupportPersonName());
        } else {
            // Issue 1 fix: exclude support personnel who are On Leave from auto-assignment
            List<Long> onLeaveIds = fetchOnLeaveUserIds();
            // Old inline filter (kept for reference — Drools rule below is behavior-identical):
            // List<SupportPersonnelCapacity> eligible = active.stream()
            //         .filter(p -> !onLeaveIds.contains(p.getSupportPersonId()))
            //         .collect(Collectors.toList());
            List<SupportPersonnelCapacity> eligible = active.stream()
                    .filter(p -> decisionService.isEligibleForAutoAssignment(
                            p.getSupportPersonId(), onLeaveIds.contains(p.getSupportPersonId())))
                    .collect(Collectors.toList());

            if (eligible.isEmpty()) {
                throw new AssignmentException(
                    "No available support personnel for auto-assignment (all are On Leave or inactive)");
            }

            // #6 Auto-assign best technician / #8 SLA-aware prioritization —
            // TimeFold picks the technician instead of plain round-robin.
            // Old round-robin call (kept for reference — TimeFold's balanceWorkload
            // constraint is behavior-equivalent for a single ticket):
            // selected = selectNextPerson(eligible, null);
            double slaMinutesRemaining = ensureSlaStartedAndGetMinutesRemaining(
                    request.getTicketId(), request.getResponseTimeHours(), request.getPriority());
            List<Technician> technicians = buildTechnicianFacts(eligible, null);
            PlanningTicket planningTicket = new PlanningTicket(
                    request.getTicketId(), request.getPriority(), slaMinutesRemaining);
            Technician chosen = technicianSelectionService
                    .selectBestTechnicians(List.of(planningTicket), technicians)
                    .get(request.getTicketId());
            selected = findEligibleById(eligible, chosen.getSupportPersonId());

            log.info("Auto-assign via TimeFold (excluding {} on-leave, slaMinutesRemaining={}): ticketId={} → personId={} ({})",
                    onLeaveIds.size(), slaMinutesRemaining, request.getTicketId(),
                    selected.getSupportPersonId(), selected.getSupportPersonName());
        }
 
        return persistAssignment(request, selected, isManual);
    }

    /**
     * Persists a resolved technician-to-ticket assignment: saves the
     * TicketAssignment row, evaluates the status/ack/push-update Drools
     * facts, pushes the assignee to ticket-service when required, and emails
     * the agent. Extracted unchanged from triggerAssignment() so the single-
     * ticket path (manual or TimeFold-auto) and the #7 batch path
     * (triggerBatchAssignment) share the exact same persistence behavior —
     * no logic here differs from what triggerAssignment always did inline.
     */
    private AssignmentResponse persistAssignment(TriggerAssignmentRequest request,
                                                  SupportPersonnelCapacity selected,
                                                  boolean isManual) {
//        TicketAssignment assignment = ticketRepo.findByTicketId(request.getTicketId())
//                .orElse(new TicketAssignment());
// 
//        assignment.setTicketId(request.getTicketId());
//        assignment.setSupportPersonId(selected.getSupportPersonId());
        String ticketType = request.getTicketType() != null
                ? request.getTicketType().toUpperCase() : "SERVICE";
         
        TicketAssignment assignment = ticketRepo
                .findByTicketIdAndTicketType(request.getTicketId(), ticketType)
                .orElse(new TicketAssignment());
         
        assignment.setTicketId(request.getTicketId());
        assignment.setTicketType(ticketType);
        assignment.setSupportPersonId(selected.getSupportPersonId());
         
        assignment.setSupportPersonName(selected.getSupportPersonName());
        assignment.setPriority(request.getPriority() != null ? request.getPriority().toUpperCase() : "MEDIUM");
        assignment.setEstimatedHours(request.getEstimatedHours());
        assignment.setResponseTimeHours(request.getResponseTimeHours());
        assignment.setRemainingHours(null);
        // Old hardcoded status/ack decision (kept for reference — Drools rules below
        // are behavior-identical):
        // assignment.setStatus(isManual ? AssignmentConstants.STATUS_OPEN : AssignmentConstants.STATUS_ASSIGNED);
        // assignment.setAssignedAt(LocalDateTime.now());
        // assignment.setAcknowledgedAt(isManual ? LocalDateTime.now() : null);
        AssignmentStatusFacts statusDecision = decisionService.evaluateNewAssignmentStatus(isManual, ticketType);
        assignment.setStatus(statusDecision.getStatus());
        assignment.setAssignedAt(LocalDateTime.now());
        assignment.setAcknowledgedAt(statusDecision.isAcknowledgedNow() ? LocalDateTime.now() : null);
        assignment.setReassigned(false);
         
        TicketAssignment saved = ticketRepo.save(assignment);	
        // Old hardcoded push-update gate (kept for reference — Drools rule above is
        // behavior-identical):
        // if (isManual && "SERVICE".equals(ticketType)) {
        if (statusDecision.isShouldUpdateTicketAssignee()) {
            try {
                updateTicketAssignee(request.getTicketId(),
                        selected.getSupportPersonId(), selected.getSupportPersonName(),
                        request.getAssignedByName(),
                        true);
            } catch (Exception e) {
                log.warn("Could not update assignee in ticket-service for ticketId={}: {}",
                        request.getTicketId(), e.getMessage());
            }
        }
         
 
        //  Step 3 — Email notification to assigned agent
        String email = resolveUserEmail(selected.getSupportPersonId());
        if (email != null) {
            sendEmail(email,
                "Ticket Assigned — #" + request.getTicketId(),
                "Ticket #" + request.getTicketId() + " has been assigned to you ("
                + selected.getSupportPersonName() + ").\n"
                + "Please acknowledge within 30 minutes via the Support Dashboard.",
                EmailEventType.TICKET_ASSIGNED, request.getTicketId());
        }
 
        return mapper.toResponse(saved);
    }

    // ── triggerBatchAssignment (#7 — handle a flood of tickets) ─────────────
    // Called with many tickets at once (e.g. from a queue/buffer built during
    // a spike). Manual requests (supportPersonId set) go through the same
    // single-ticket path as triggerAssignment — batching only changes how the
    // *auto* subset is solved: jointly, in one TimeFold solve, instead of one
    // ticket at a time. That joint solve is what makes it a true batch solve
    // rather than sequential single-ticket solves.
    @Override
    public List<AssignmentResponse> triggerBatchAssignment(List<TriggerAssignmentRequest> requests) {
        if (requests == null || requests.isEmpty()) {
            return List.of();
        }
        log.info("Triggering batch assignment for {} tickets", requests.size());

        List<SupportPersonnelCapacity> active = capacityRepo.findByActiveTrue();
        if (active.isEmpty()) {
            throw new AssignmentException("No active support personnel available");
        }

        List<Long> onLeaveIds = fetchOnLeaveUserIds();
        List<SupportPersonnelCapacity> eligible = active.stream()
                .filter(p -> decisionService.isEligibleForAutoAssignment(
                        p.getSupportPersonId(), onLeaveIds.contains(p.getSupportPersonId())))
                .collect(Collectors.toList());

        List<AssignmentResponse> responses = new ArrayList<>();
        List<TriggerAssignmentRequest> autoRequests = new ArrayList<>();
        List<PlanningTicket> planningTickets = new ArrayList<>();

        for (TriggerAssignmentRequest request : requests) {
            boolean isManual = request.getSupportPersonId() != null;
            if (isManual) {
                SupportPersonnelCapacity selected = active.stream()
                        .filter(p -> p.getSupportPersonId().equals(request.getSupportPersonId()))
                        .findFirst()
                        .orElseThrow(() -> new AssignmentException(
                                "Support person " + request.getSupportPersonId() + " not found or inactive"));
                responses.add(persistAssignment(request, selected, true));
                continue;
            }

            if (eligible.isEmpty()) {
                throw new AssignmentException(
                    "No available support personnel for auto-assignment (all are On Leave or inactive)");
            }
            double slaMinutesRemaining = ensureSlaStartedAndGetMinutesRemaining(
                    request.getTicketId(), request.getResponseTimeHours(), request.getPriority());
            planningTickets.add(new PlanningTicket(request.getTicketId(), request.getPriority(), slaMinutesRemaining));
            autoRequests.add(request);
        }

        if (!autoRequests.isEmpty()) {
            // One joint solve across every auto ticket in the batch, weighed
            // against the same technician pool — this is the actual "handle a
            // sudden flood" behavior: workload balance and SLA urgency are
            // resolved together instead of ticket-by-ticket.
            List<Technician> technicians = buildTechnicianFacts(eligible, null);
            Map<Long, Technician> assignments =
                    technicianSelectionService.selectBestTechnicians(planningTickets, technicians);

            for (TriggerAssignmentRequest request : autoRequests) {
                Technician chosen = assignments.get(request.getTicketId());
                SupportPersonnelCapacity selected = findEligibleById(eligible, chosen.getSupportPersonId());
                responses.add(persistAssignment(request, selected, false));
            }
        }

        return responses;
    }
 
    // ── acknowledgeTicket ────────────────────────────────────────────────────
    @Override
    @Transactional
    public AssignmentResponse acknowledgeTicket(AcknowledgeRequest request) {
        TicketAssignment assignment = ticketRepo.findByTicketId(request.getTicketId())
                .orElseThrow(() -> new ResourceNotFoundException(
                        AssignmentConstants.TICKET_NOT_FOUND + request.getTicketId()));
 
        if (!assignment.getSupportPersonId().equals(request.getSupportPersonId())) {
            throw new AssignmentException("Only the assigned support person can acknowledge this ticket");
        }
 
        assignment.setStatus(AssignmentConstants.STATUS_OPEN);
        assignment.setAcknowledgedAt(LocalDateTime.now());
        TicketAssignment saved = ticketRepo.save(assignment);
 
        // updateTicketAssignee writes IN_PROGRESS history inside ticket-service.
        // We do NOT write another ASSIGNED row here — that was already written
        // in triggerAssignment(). This call only ensures the ticket record has
        // the correct assigneeId/assigneeName if it was missed earlier.
        try {
            updateTicketAssignee(assignment.getTicketId(),
                    assignment.getSupportPersonId(), assignment.getSupportPersonName(),
                    null, false); // acknowledge = not a new manual assignment, skip ASSIGNED row
        } catch (Exception e) {
            log.warn("Could not update assignee in ticket-service on acknowledge for ticketId={}: {}",
                    request.getTicketId(), e.getMessage());
        }
 
        // Email the requester (non-fatal)
        String requesterEmail = resolveRequesterEmail(request.getTicketId());
        if (requesterEmail != null) {
            try {
                sendEmail(requesterEmail,
                    "Ticket #" + assignment.getTicketId() + " — Assigned and In Progress",
                    "Your IT service ticket #" + assignment.getTicketId()
                    + " has been assigned to " + assignment.getSupportPersonName()
                    + " and is now in progress.",
                    EmailEventType.ASSIGNMENT_ACKNOWLEDGED, assignment.getTicketId());
            } catch (Exception e) {
                log.warn("Email failed: {}", e.getMessage());
            }
        }
 
        return mapper.toResponse(saved);
    }
 
    // ── checkAndReassignIfTimeout ────────────────────────────────────────────
    @Override
    public AssignmentResponse checkAndReassignIfTimeout(Long ticketId) {
        TicketAssignment assignment = ticketRepo.findByTicketId(ticketId)
                .orElseThrow(() -> new ResourceNotFoundException(AssignmentConstants.TICKET_NOT_FOUND + ticketId));
 
        if (assignment.getAcknowledgedAt() != null ||
            !AssignmentConstants.STATUS_ASSIGNED.equals(assignment.getStatus())) {
            return mapper.toResponse(assignment);
        }
 
        // Old hardcoded check (kept for reference — Drools rule below is behavior-identical,
        // defaulting to 30 minutes for every priority just like this line did):
        // if (!LocalDateTime.now().isAfter(assignment.getAssignedAt().plusMinutes(30))) {
        //     return mapper.toResponse(assignment);
        // }
        int timeoutMinutes = decisionService.reassignmentTimeoutMinutes(assignment.getPriority());
        if (!LocalDateTime.now().isAfter(assignment.getAssignedAt().plusMinutes(timeoutMinutes))) {
            return mapper.toResponse(assignment);
        }
 
        List<SupportPersonnelCapacity> active = capacityRepo.findByActiveTrue();
        Long currentPersonId = assignment.getSupportPersonId();
        String previousName  = assignment.getSupportPersonName();
 
        // TimeFold reassignment — same solver as the auto-assign path, with the
        // timed-out technician excluded from the candidate pool.
        // Old round-robin call (kept for reference):
        // SupportPersonnelCapacity next = selectNextPerson(active, currentPersonId);
        double slaMinutesRemaining = ensureSlaStartedAndGetMinutesRemaining(
                ticketId, assignment.getResponseTimeHours(), assignment.getPriority());
        List<Technician> technicians = buildTechnicianFacts(active, currentPersonId);
        PlanningTicket planningTicket = new PlanningTicket(ticketId, assignment.getPriority(), slaMinutesRemaining);
        Technician chosenTechnician = technicianSelectionService
                .selectBestTechnicians(List.of(planningTicket), technicians)
                .get(ticketId);
        SupportPersonnelCapacity next = findEligibleById(active, chosenTechnician.getSupportPersonId());
 
        assignment.setSupportPersonId(next.getSupportPersonId());
        assignment.setSupportPersonName(next.getSupportPersonName());
        assignment.setRemainingHours(null);
        assignment.setStatus(AssignmentConstants.STATUS_REASSIGNED);
        assignment.setAssignedAt(LocalDateTime.now());
        assignment.setReassigned(true);
        ticketRepo.save(assignment);
 
        // Write ASSIGNED history for the reassignment
        writeHistory(
            ticketId,
            "ASSIGNED",
            "Reassigned to " + next.getSupportPersonName()
                + " (previous agent " + previousName + " did not acknowledge in time)",
            0L,
            "System"
        );
 
        // Update ticket-service with new assignee (auto reassign = not manual)
        updateTicketAssignee(ticketId, next.getSupportPersonId(), next.getSupportPersonName(),
                null, false);
 
        String managerEmail = resolveUserEmail(itsmManagerUserId);
        if (managerEmail != null) {
            sendEmail(managerEmail,
                "Ticket Not Acknowledged — Escalation #" + ticketId,
                previousName + " did not acknowledge ticket #" + ticketId
                + " within 30 minutes. The ticket has been reassigned to "
                + next.getSupportPersonName() + ".",
                EmailEventType.ASSIGNMENT_ESCALATED, ticketId);
        }
 
        String newEmail = resolveUserEmail(next.getSupportPersonId());
        if (newEmail != null) {
            sendEmail(newEmail,
                "Ticket Reassigned to You — #" + ticketId,
                "Ticket #" + ticketId + " has been reassigned to you ("
                + next.getSupportPersonName() + "). "
                + "Please acknowledge within 30 minutes via the Support Dashboard.",
                EmailEventType.TICKET_REASSIGNED, ticketId);
        }
 
        return mapper.toResponse(assignment);
    }
 
    @Override
    @Transactional(readOnly = true)
    public AssignmentResponse getAssignment(Long ticketId) {
        return mapper.toResponse(ticketRepo.findByTicketId(ticketId)
                .orElseThrow(() -> new ResourceNotFoundException(AssignmentConstants.TICKET_NOT_FOUND + ticketId)));
    }
 
    @Override
    @Transactional(readOnly = true)
    public List<AssignmentResponse> getAssignmentsBySupportPerson(Long supportPersonId) {
        return ticketRepo.findBySupportPersonId(supportPersonId)
                .stream().map(mapper::toResponse).collect(Collectors.toList());
    }
 
    @Override
    public void addSupportPersonnelCapacity(Long userId, String fullName) {
        boolean exists = capacityRepo.findByActiveTrue()
                .stream()
                .anyMatch(c -> c.getSupportPersonId().equals(userId));
 
        // Old hardcoded duplicate check (kept for reference — Drools rule below is
        // behavior-identical):
        // if (exists) {
        if (!decisionService.shouldCreateCapacityEntry(exists)) {
            log.info("Capacity entry already exists for userId={}, skipping", userId);
            return;
        }
 
        SupportPersonnelCapacity cap = new SupportPersonnelCapacity();
        cap.setSupportPersonId(userId);
        cap.setSupportPersonName(fullName != null && !fullName.isBlank() ? fullName : "Support Personnel");
        cap.setServiceType("IT");
        cap.setActive(true);
        cap.setTotalResponseTimeHours(0.0);
        cap.setTotalEstimatedHours(0.0);
        capacityRepo.save(cap);
 
        log.info("Added support personnel capacity for userId={}, name={}", userId, fullName);
    }
 
    @Override
    @Transactional(readOnly = true)
    public List<Map<String, Object>> getAllAssignments() {
        return ticketRepo.findAll().stream().map(a -> {
            Map<String, Object> m = new java.util.LinkedHashMap<>();
            m.put("assignmentId",      a.getAssignmentId());
            m.put("ticketId",          a.getTicketId());
            m.put("supportPersonId",   a.getSupportPersonId());
            m.put("supportPersonName", a.getSupportPersonName());
            m.put("status",            a.getStatus());
            m.put("assignedAt",        a.getAssignedAt());
            m.put("acknowledgedAt",    a.getAcknowledgedAt());
            m.put("priority",          a.getPriority());
            m.put("reassigned",        a.getReassigned());
            return m;
        }).toList();
    }
 
    @Override
    @Transactional(readOnly = true)
    public List<AssignmentResponse> getAssignmentsByStatus(String status) {
        return ticketRepo.findByStatus(status.toUpperCase())
                .stream()
                .map(mapper::toResponse)
                .toList();
    }
 
    // ── Private helpers ──────────────────────────────────────────────────────
 
    /**
     * Calls PUT /api/tickets/{ticketId}/assign on ticket-service.
     * Passes assignedByName and isManual so ticket-service can write:
     *   ASSIGNED  → "Ticket assigned to Muthu by ITSM Manager Santhosh"
     *   IN_PROGRESS → "Status changed to In Progress"
     */
    private void updateTicketAssignee(Long ticketId, Long assigneeId, String assigneeName,
                                       String assignedByName, boolean isManual) {
        Map<String, Object> body = new HashMap<>();
        body.put("assigneeId",    assigneeId);
        body.put("assigneeName",  assigneeName != null ? assigneeName : "");
        body.put("assignedByName", assignedByName != null ? assignedByName : "");
        body.put("isManual",      isManual);
        ticketClient.assignTicket(ticketId, body);
        log.info("Ticket #{} assignee updated in ticket-service: {} (id={}) isManual={}",
                ticketId, assigneeName, assigneeId, isManual);
    }
 
    /**
     * Writes a history row to ticket-service via POST /api/tickets/{ticketId}/history.
     * Non-fatal — logs a warning on failure so the main assignment flow is never blocked.
     *
     * @param ticketId      the ticket to write history for
     * @param status        value from TicketStatus enum (e.g. "ASSIGNED", "IN_PROGRESS")
     * @param remarks       human-readable description shown in the History tab
     * @param changedBy     userId of the actor (0 = System)
     * @param changedByName display name shown in the History tab
     */
    private void writeHistory(Long ticketId, String status, String remarks,
                               Long changedBy, String changedByName) {
        try {
            Map<String, Object> body = new HashMap<>();
            body.put("status",        status);
            body.put("remarks",       remarks);
            body.put("changedBy",     changedBy != null ? changedBy : 0L);
            body.put("changedByName", changedByName != null ? changedByName : "System");
            ticketClient.addHistory(ticketId, body);
            log.info("History written for ticketId={} status={} by={}", ticketId, status, changedByName);
        } catch (Exception e) {
            log.warn("Could not write history for ticketId={}: {}", ticketId, e.getMessage());
        }
    }
 
    /**
     * Issue 1: Fetches userIds currently marked On Leave from ticket-service.
     * Falls back to empty list if ticket-service is unavailable so auto-assignment
     * is never fully blocked by a downstream failure.
     */
    @SuppressWarnings("unchecked")
    private java.util.List<Long> fetchOnLeaveUserIds() {
        try {
            Map<String, Object> response = supportResourceClient.getUserIdsOnLeave();
            Object data = response.get("data");
            if (data instanceof java.util.List<?> list) {
                return list.stream()
                        .filter(o -> o != null)
                        .map(o -> Long.valueOf(o.toString()))
                        .collect(Collectors.toList());
            }
        } catch (Exception e) {
            log.warn("[SupportResource] Could not fetch on-leave user ids: {}. " +
                     "Proceeding with all active personnel.", e.getMessage());
        }
        return java.util.Collections.emptyList();
    }

    /**
     * Issue 2: Fetches availability status map { userId → "AVAILABLE"/"ON_LEAVE" }
     * from ticket-service to enrich the capacity/all endpoint response.
     */
    @SuppressWarnings("unchecked")
    public java.util.Map<Long, String> fetchAvailabilityStatusMap() {
        java.util.Map<Long, String> statusMap = new java.util.HashMap<>();
        try {
            Map<String, Object> response = supportResourceClient.getAllSupportResources();
            Object data = response.get("data");
            if (data instanceof java.util.List<?> list) {
                for (Object item : list) {
                    if (item instanceof Map<?, ?> m) {
                        Object userId  = m.get("userId");
                        Object status  = m.get("status");
                        if (userId != null && status != null) {
                            statusMap.put(Long.valueOf(userId.toString()), status.toString());
                        }
                    }
                }
            }
        } catch (Exception e) {
            log.warn("[SupportResource] Could not fetch availability status map: {}", e.getMessage());
        }
        return statusMap;
    }

    // Back-compat overload — publishes as GENERIC when the caller hasn't
    // tagged a specific lifecycle event.
    private void sendEmail(String to, String subject, String body) {
        sendEmail(to, subject, body, EmailEventType.GENERIC, null);
    }

    // Publishes to Kafka instead of calling mail-service synchronously over
    // Feign. Never throws — a broker hiccup must not roll back the
    // assignment transaction that triggered the email.
    private void sendEmail(String to, String subject, String body, EmailEventType eventType, Long ticketId) {
        try {
            emailEventProducer.publish(eventType, to, subject, body, false, ticketId, null);
            log.info("Email event {} published to {}", eventType, to);
        } catch (Exception ex) {
            log.warn("Email event {} publish failed to {}: {}", eventType, to, ex.getMessage());
        }
    }
 
    @SuppressWarnings("unchecked")
    private String resolveUserEmail(Long userId) {
        if (userId == null || userId <= 0) return null;
        try {
            Map<String, Object> body = masterDataClient.getUserById(userId);
            if (body != null && body.get("data") instanceof Map) {
                Map<String, Object> data = (Map<String, Object>) body.get("data");
                Object email = data.get("email");
                if (email instanceof String s && !s.isBlank() && !s.contains("@itsm.com")) {
                    return s;
                }
            }
        } catch (Exception ex) {
            log.warn("Could not resolve email for userId={}: {}", userId, ex.getMessage());
        }
        return null;
    }
 
    @SuppressWarnings("unchecked")
    private String resolveRequesterEmail(Long ticketId) {
        if (ticketId == null) return null;
        try {
            Map<String, Object> body = ticketClient.getTicketById(ticketId);
            if (body != null && body.get("data") instanceof Map) {
                Map<String, Object> data = (Map<String, Object>) body.get("data");
                Object userId = data.get("requestedById");
                if (userId != null) return resolveUserEmail(Long.parseLong(userId.toString()));
            }
        } catch (Exception ex) {
            log.warn("Could not resolve requester email for ticketId={}: {}", ticketId, ex.getMessage());
        }
        return null;
    }
}