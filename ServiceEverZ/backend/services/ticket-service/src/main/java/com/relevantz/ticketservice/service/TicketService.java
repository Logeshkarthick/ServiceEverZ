package com.relevantz.ticketservice.service;
 
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;
 
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
 
import com.relevantz.ticketservice.client.UserServiceClient;
import com.relevantz.ticketservice.dto.AddCommentRequest;
import com.relevantz.ticketservice.dto.ApprovalResponse;
import com.relevantz.ticketservice.dto.CancelTicketRequest;
import com.relevantz.ticketservice.dto.CommentResponse;
import com.relevantz.ticketservice.dto.CreateTicketRequest;
import com.relevantz.ticketservice.dto.HistoryResponse;
import com.relevantz.ticketservice.dto.ReopenTicketRequest;
import com.relevantz.ticketservice.dto.SlaResponse;
import com.relevantz.ticketservice.dto.TicketResponse;
import com.relevantz.ticketservice.dto.UpdateTicketStatusRequest;
import com.relevantz.ticketservice.exception.BadRequestException;
import com.relevantz.ticketservice.exception.ResourceNotFoundException;
import com.relevantz.ticketservice.model.Priority;
import com.relevantz.ticketservice.model.Ticket;
import com.relevantz.ticketservice.model.TicketAttachments;
import com.relevantz.ticketservice.model.TicketComment;
import com.relevantz.ticketservice.model.TicketHistory;
import com.relevantz.ticketservice.model.TicketItemTimePeriod;
import com.relevantz.ticketservice.model.TicketQueue;
import com.relevantz.ticketservice.model.TicketStatus;
import com.relevantz.ticketservice.repository.TicketAccessPeriodRepository;
import com.relevantz.ticketservice.repository.TicketAttachmentRepository;
import com.relevantz.ticketservice.repository.TicketCommentRepository;
import com.relevantz.ticketservice.repository.TicketHistoryRepository;
import com.relevantz.ticketservice.repository.TicketItemTimePeriodRepository;
import com.relevantz.ticketservice.repository.TicketQueueRepository;
import com.relevantz.ticketservice.repository.TicketRepository;
 
@Service
@Transactional
public class TicketService {
 
	private static final String FALLBACK_REQUESTER_EMAIL = "santhoshraman7155@gmail.com";
 
	private final TicketRepository ticketRepository;
	private final TicketCommentRepository commentRepository;
	private final TicketHistoryRepository historyRepository;
	private final TicketAttachmentRepository attachmentRepository;
	private final TicketQueueRepository queueRepository;
	private final TicketItemTimePeriodRepository timePeriodRepository;
	private final com.relevantz.ticketservice.client.ApprovalClient approvalClient;
	private final TicketRelationshipService relationshipService;
	private final TicketAccessPeriodRepository accessPeriodRepo;
	private final CsatService csatService;
	private final UserServiceClient userServiceClient;
	private final SlaPolicyResolver slaPolicyResolver;
 
	@Value("${sla.hours.LOW:72}")
	private int slaLow;
	@Value("${sla.hours.MEDIUM:24}")
	private int slaMedium;
	@Value("${sla.hours.HIGH:8}")
	private int slaHigh;
	@Value("${sla.hours.CRITICAL:4}")
	private int slaCritical;
 
	private final AtomicLong ticketSeq = new AtomicLong(System.currentTimeMillis() % 10000);
	private final com.relevantz.ticketservice.kafka.EmailEventProducer emailEventProducer;
 
	public TicketService(TicketRepository ticketRepository, TicketCommentRepository commentRepository,
			TicketHistoryRepository historyRepository, TicketAttachmentRepository attachmentRepository,
			TicketQueueRepository queueRepository, TicketItemTimePeriodRepository timePeriodRepository,
			com.relevantz.ticketservice.client.ApprovalClient approvalClient,
			TicketRelationshipService relationshipService, TicketAccessPeriodRepository accessPeriodRepo,
			CsatService csatService, UserServiceClient userServiceClient,
			com.relevantz.ticketservice.kafka.EmailEventProducer emailEventProducer,
			SlaPolicyResolver slaPolicyResolver) {
		this.slaPolicyResolver = slaPolicyResolver;
		this.ticketRepository = ticketRepository;
		this.commentRepository = commentRepository;
		this.historyRepository = historyRepository;
		this.attachmentRepository = attachmentRepository;
		this.queueRepository = queueRepository;
		this.timePeriodRepository = timePeriodRepository;
		this.approvalClient = approvalClient;
		this.relationshipService = relationshipService;
		this.accessPeriodRepo = accessPeriodRepo;
		this.csatService = csatService;
		this.userServiceClient = userServiceClient;
		this.emailEventProducer = emailEventProducer;
	}
 
	/*
	 * ========================================================= CREATE TICKET
	 * =========================================================
	 */
	public TicketResponse createTicket(CreateTicketRequest req) {
 
		Ticket ticket = new Ticket();
 
		ticket.setTicketNumber(generateTicketNumber());
		ticket.setSubject(req.getSubject());
		ticket.setDescription(req.getDescription());
		ticket.setCategoryName(req.getCategory());
 
		// FIX 1 & 2: Use effective getters — resolves requestedById OR requesterId
		ticket.setUserId(req.getEffectiveRequesterId());
		ticket.setRequesterName(req.getEffectiveRequesterName());
		ticket.setPriority(req.getEffectivePriority());
 
		// FIX 2: Map all hierarchy IDs so the duplicate scorer can use them
		ticket.setCategoryId(req.getCategoryId() != null ? req.getCategoryId().longValue() : null);
		ticket.setSubCategoryId(req.getSubCategoryId() != null ? req.getSubCategoryId().longValue() : null);
		ticket.setItemId(req.getItemId() != null ? req.getItemId().longValue() : null);
		ticket.setAssetId(req.getAssetId());
		ticket.setLocation(req.getLocation());
		ticket.setProjectId(req.getProjectId());
		ticket.setTypeId(req.getTypeId());
		ticket.setTypeName(req.getTypeName());
 
		ticket.setStatus(TicketStatus.OPEN);
 
		LocalDateTime now = LocalDateTime.now();
		ticket.setSlaStartTime(now);
		// BUG FIX: deadline now derived from the SLA Management Policy configured
		// in the ITSM dashboard (see resolutionMinutesFor), not a hardcoded value.
		ticket.setSlaDeadline(now.plusMinutes(resolutionMinutesFor(req.getEffectivePriority())));
		ticket.setSlaBreached(false);
 
		Ticket saved = ticketRepository.save(ticket);
		try {
			relationshipService.runDuplicateDetection(saved);
		} catch (Exception e) {
			// FIX 3: Always log detection failures
			System.err.println(
					"[WARN] Duplicate detection failed for ticket " + saved.getTicketId() + ": " + e.getMessage());
		}
 
		recordHistory(saved, TicketStatus.OPEN, "Ticket created");
 
		return TicketResponse.from(saved, List.of(), List.of(), List.of(), List.of(), null);
	}
 
	/*
	 * ========================================================= GET TICKET DETAILS
	 * =========================================================
	 */
	public TicketResponse getTicketById(Long ticketId) {
 
		Ticket ticket = findTicketOrThrow(ticketId);
 
		List<TicketComment> comments = commentRepository.findByTicketIdOrderByCreatedAtAsc(ticketId);
		List<TicketAttachments> attachments = attachmentRepository.findByTicketId(ticketId);
		List<TicketQueue> queue = queueRepository.findByTicketId(ticketId);
		TicketItemTimePeriod timePeriod = timePeriodRepository.findByTicketId(ticketId);
 
		// FIXED: fetch real approval status from ticket_approvals via approval-service
		ApprovalResponse approvalResponse = null;
		try {
			java.util.Map<String, Object> apiResp = approvalClient.getApprovalByTicket(ticketId);
			approvalResponse = ApprovalResponse.fromMap(apiResp);
		} catch (Exception e) {
			// approval-service may not have a record yet (draft tickets) — safe to ignore
			System.err.println("No approval record for ticket " + ticketId + ": " + e.getMessage());
		}
		TicketResponse response = TicketResponse.from(ticket, attachments, comments, queue, List.of(), timePeriod,
				approvalResponse);
 
		accessPeriodRepo.findByTicketId(ticketId)
				.ifPresent(ap -> response.setAccessRequiredTill(ap.getAccessRequiredTill()));
		return response;
	}
 
	public List<TicketResponse> getDraftsByUser(Long userId) {
		return ticketRepository.findByUserIdAndDraftTrueOrderByUpdatedAtDesc(userId).stream()
				.map(ticket -> TicketResponse.from(ticket, List.of(), List.of(), List.of(), List.of(), null)).toList();
	}
 
	/*
	 * ========================================================= COMMENTS
	 * =========================================================
	 */
	public CommentResponse addComment(Long ticketId, AddCommentRequest req) {
 
		Ticket ticket = findTicketOrThrow(ticketId);
 
		if ("END_USER".equalsIgnoreCase(req.getAuthorRole()) && !ticket.isAllowUserReply()) {
 
			throw new BadRequestException("User replies are disabled for this ticket");
		}
 
		TicketComment comment = new TicketComment();
		comment.setTicketId(ticketId);
		comment.setUserId(req.getAuthorId());
		comment.setComment(req.getBody());
		comment.setCreatedBy(req.getAuthorId());
		comment.setAuthorName(req.getAuthorName());
		System.err.println(req.getAuthorName());
		comment.setAuthorRole(req.getAuthorRole());
		System.err.println(req.getAuthorRole());
		comment.setChannel(req.getChannel());
		return CommentResponse.from(commentRepository.save(comment));
	}
 
	public List<CommentResponse> getCommentsByChannel(Long ticketId, String channel) {
		return commentRepository.findByTicketIdAndChannelOrderByCreatedAtAsc(ticketId, channel).stream()
				.map(CommentResponse::from).toList();
	}
 
	public List<CommentResponse> getComments(Long ticketId) {
		return commentRepository.findByTicketIdOrderByCreatedAtAsc(ticketId).stream().map(CommentResponse::from)
				.toList();
	}
 
	/*
	 * ========================================================= HISTORY
	 * =========================================================
	 */
	public List<HistoryResponse> getHistory(Long ticketId) {
		return historyRepository.findByTicketIdOrderByCreatedAtAsc(ticketId).stream().map(HistoryResponse::from)
				.toList();
	}
 
	// ✅ NEW — called from TicketController POST /{id}/history
	// Allows assignment-service and approval-service to write history rows
	// without duplicating the TicketHistory entity
	public void addHistoryEntry(Long ticketId, TicketStatus status, String remarks, Long changedBy,
			String changedByName) {
		try {
			TicketHistory h = new TicketHistory();
			h.setTicketId(ticketId);
			h.setStatus(status);
			h.setRemarks(remarks);
			h.setChangedBy(changedBy != null ? changedBy : 0L);
			h.setChangedByName(changedByName != null ? changedByName : "System");
			h.setCreatedAt(LocalDateTime.now());
			historyRepository.save(h);
		} catch (Exception e) {
			System.err.println("[WARN] addHistoryEntry failed for ticket " + ticketId + ": " + e.getMessage());
		}
	}
 
	/*
	 * ========================================================= UPDATE STATUS
	 * =========================================================
	 */
	public TicketResponse updateTicketStatus(Long id, UpdateTicketStatusRequest req) {
 
		Ticket ticket = findTicketOrThrow(id);
 
		if (ticket.getStatus() == TicketStatus.CLOSED) {
			throw new BadRequestException("Closed ticket cannot be updated");
		}
 
		TicketStatus next = req.getStatus();
		ticket.setStatus(next);
 
		LocalDateTime now = LocalDateTime.now();
 
		// ✅ FIX 1: Safe response time calculation
		if (next == TicketStatus.IN_PROGRESS) {
 
			if (ticket.getSlaStartTime() != null) {
				long min = java.time.Duration.between(ticket.getSlaStartTime(), now).toMinutes();
 
				ticket.setResponseTimeMinutes(min);
			} else {
				System.err.println("⚠ SLA Start Time NULL (IN_PROGRESS) for ticket: " + ticket.getTicketId());
			}
		}
 
		// ✅ FIX 2: Safe resolution time calculation (CLOSE / RESOLVE)
		if (next == TicketStatus.RESOLVED || next == TicketStatus.CLOSED) {
 
			ticket.setResolutionNotes(req.getResolutionNotes());
 
			if (ticket.getSlaStartTime() != null) {
				long min = java.time.Duration.between(ticket.getSlaStartTime(), now).toMinutes();
 
				ticket.setResolutionTimeMinutes(min);
 
			} else {
				System.err.println("⚠ SLA Start Time NULL (CLOSED/RESOLVED) for ticket: " + ticket.getTicketId());
			}
		}
 
		// ✅ SLA breach check
		if (ticket.getSlaDeadline() != null && now.isAfter(ticket.getSlaDeadline())) {
			ticket.setSlaBreached(true);
		}
 
		Ticket saved = ticketRepository.save(ticket);
 
		recordHistory(saved, next, "Status changed to " + next, req.getChangedById(), req.getChangedBy());
		if (next == TicketStatus.RESOLVED || next == TicketStatus.CLOSED) {
			relationshipService.propagateDependencyResolution(saved.getTicketId());
			relationshipService.autoCloseParentIfAllChildrenResolved(saved.getTicketId());
 
			// ✅ FIX: Auto-trigger CSAT/feedback survey email to the requester.
			// CsatService.triggerSurveyIfNeeded() is idempotent (safe on reopen/reclose).
			try {
				String requesterEmail = resolveRequesterEmail(saved.getUserId());
				csatService.triggerSurveyIfNeeded(saved.getTicketId(), requesterEmail);
			} catch (Exception e) {
				// Never let a CSAT/email failure roll back the status update itself
				System.err.println(
						"⚠ Failed to trigger CSAT survey for ticket " + saved.getTicketId() + ": " + e.getMessage());
			}
		}
		if (next == TicketStatus.CLOSED) {
			try {
				String requesterEmail = resolveRequesterEmail(saved.getUserId());
				String requesterName = (saved.getRequesterName() != null && !saved.getRequesterName().isBlank())
						? saved.getRequesterName() : "Requester";
				emailEventProducer.publish(com.relevantz.ticketservice.event.EmailEventType.TICKET_CLOSED,
						requesterEmail,
						"Ticket Closed — " + saved.getTicketNumber(),
						"Dear " + requesterName + ",\n\nYour ticket " + saved.getTicketNumber()
								+ " has been closed.\nSubject: " + saved.getSubject()
								+ "\n\nIf the issue recurs, please raise a new ticket.\n\nServiceEverZ Team",
						false, saved.getTicketId(), saved.getTicketNumber());
			} catch (Exception e) {
				System.err.println(
						"⚠ Failed to publish TICKET_CLOSED email event for ticket " + saved.getTicketId() + ": "
								+ e.getMessage());
			}
		}
		return TicketResponse.from(saved, List.of(), List.of(), List.of(), List.of(), null);
	}
 
	/*
	 * ========================================================= RESOLVE REQUESTER
	 * EMAIL (for CSAT survey dispatch) — Ticket has no email field, so look it up
	 * via user-service. Falls back to a default if not found.
	 * =========================================================
	 */
	private String resolveRequesterEmail(Long userId) {
		if (userId == null) {
			return FALLBACK_REQUESTER_EMAIL;
		}
		try {
			Map<String, Object> body = userServiceClient.getUserById(userId);
			if (body != null) {
				Object email = body.get("email");
				if (email instanceof String s && !s.isBlank()) {
					return s;
				}
			}
		} catch (Exception ex) {
			System.err.println("⚠ user-service email lookup failed for userId=" + userId + ": " + ex.getMessage());
		}
		return FALLBACK_REQUESTER_EMAIL;
	}
 
	/*
	 * ========================================================= REOPEN TICKET (✅
	 * FIXED) =========================================================
	 */
	public TicketResponse reopenTicket(Long id, ReopenTicketRequest req) {
 
		Ticket t = findTicketOrThrow(id);
 
		// BUG FIX: support personnel must be able to reopen a ticket after it was
		// closed as well as after it was resolved (previously CLOSED was final).
		if (t.getStatus() != TicketStatus.RESOLVED && t.getStatus() != TicketStatus.CLOSED) {
			throw new BadRequestException("Only resolved or closed tickets can be reopened");
		}
 
		t.setStatus(TicketStatus.REOPENED);
 
		LocalDateTime now = LocalDateTime.now();
		t.setSlaStartTime(now);
		// BUG FIX: same policy-driven deadline calculation as ticket creation.
		t.setSlaDeadline(now.plusMinutes(resolutionMinutesFor(t.getPriority())));
		t.setSlaBreached(false);
 
		Ticket saved = ticketRepository.save(t);
 
		recordHistory(saved, TicketStatus.REOPENED, req.getReason(), req.getRequestedById(), req.getRequestedBy());
 
		try {
			String requesterEmail = resolveRequesterEmail(saved.getUserId());
			String requesterName = (saved.getRequesterName() != null && !saved.getRequesterName().isBlank())
					? saved.getRequesterName() : "Requester";
			emailEventProducer.publish(com.relevantz.ticketservice.event.EmailEventType.TICKET_REOPENED,
					requesterEmail,
					"Ticket Reopened — " + saved.getTicketNumber(),
					"Dear " + requesterName + ",\n\nYour ticket " + saved.getTicketNumber()
							+ " has been reopened.\nReason: " + req.getReason()
							+ "\n\nOur team will follow up shortly.\n\nServiceEverZ Team",
					false, saved.getTicketId(), saved.getTicketNumber());
		} catch (Exception e) {
			System.err.println(
					"⚠ Failed to publish TICKET_REOPENED email event for ticket " + saved.getTicketId() + ": "
							+ e.getMessage());
		}
 
		return TicketResponse.from(saved, List.of(), List.of(), List.of(), List.of(), null);
	}
 
	/*
	 * ========================================================= ASSIGN
	 * =========================================================
	 */
 	public TicketResponse assignTicket(Long id, Long assigneeId, String name, String assignedByName, boolean isManual) {
 
 		Ticket ticket = findTicketOrThrow(id);
 		String agentLabel = (name != null && !name.isBlank()) ? name : "Agent";
 		TicketStatus currentStatus = ticket.getStatus();
 
 		if (isManual) {
 			// MANUAL ASSIGN: ITSM Manager picked someone directly.
 			// Save assigneeId + set IN_PROGRESS immediately — no acknowledge needed.
 			if (currentStatus == TicketStatus.OPEN) {
 				ticket.setAssigneeId(assigneeId);
 				ticket.setAssigneeName(name);
 				ticket.setStatus(TicketStatus.IN_PROGRESS);
 				Ticket saved = ticketRepository.save(ticket);
 				recordHistory(saved, TicketStatus.ASSIGNED,
 						"Ticket assigned to " + agentLabel + " by ITSM Manager " + assignedByName, 0L, assignedByName);
 				recordHistory(saved, TicketStatus.IN_PROGRESS, "Status changed to In Progress", 0L, "System");
 				return TicketResponse.from(saved, List.of(), List.of(), List.of(), List.of(), null);
 			}
 		} else {
 			// AUTO ACKNOWLEDGE: support person clicked Acknowledge.
 			// Only NOW save assigneeId + assigneeName to ticket table and move to IN_PROGRESS.
 			// Before this point assigneeId is NULL so ticket does NOT appear in My Tickets.
 			if (currentStatus == TicketStatus.OPEN) {
 				ticket.setAssigneeId(assigneeId);
 				ticket.setAssigneeName(name);
 				ticket.setStatus(TicketStatus.IN_PROGRESS);
 				Ticket saved = ticketRepository.save(ticket);
 				recordHistory(saved, TicketStatus.ASSIGNED,
 						"Ticket acknowledged and assigned to " + agentLabel, 0L, agentLabel);
 				recordHistory(saved, TicketStatus.IN_PROGRESS, "Status changed to In Progress", 0L, agentLabel);
 				return TicketResponse.from(saved, List.of(), List.of(), List.of(), List.of(), null);
 			}
 		}
 
 		// Fallback — ticket not in OPEN status. Return current state without changes.
 		return TicketResponse.from(ticket, List.of(), List.of(), List.of(), List.of(), null);
 	}
 
	/*
	 * ========================================================= SLA
	 * =========================================================
	 */
	public SlaResponse getTicketSla(Long id) {
		try {
			Ticket t = findTicketOrThrow(id);

			// BUG FIX: if the SLA was never stamped (older rows / drafts) build it
			// from the configured SLA Management Policy instead of returning nothing.
			if (t.getSlaDeadline() == null) {
				LocalDateTime start = t.getSlaStartTime() != null ? t.getSlaStartTime() : LocalDateTime.now();
				t.setSlaStartTime(start);
				t.setSlaDeadline(start.plusMinutes(resolutionMinutesFor(t.getPriority())));
				ticketRepository.save(t);
			}

			// While the clock is paused (ON_HOLD) it must not keep running down.
			LocalDateTime reference = (Boolean.TRUE.equals(t.getSlaPaused()) && t.getSlaPauseTime() != null)
					? t.getSlaPauseTime() : LocalDateTime.now();
			long seconds = java.time.Duration.between(reference, t.getSlaDeadline()).getSeconds();

			// Full SLA window for this ticket (start → deadline), so the UI's
			// progress bar and the countdown always agree with the policy.
			long total = t.getSlaStartTime() != null
					? java.time.Duration.between(t.getSlaStartTime(), t.getSlaDeadline()).getSeconds()
					: resolutionMinutesFor(t.getPriority()) * 60L;

			return new SlaResponse(t.getPriority().name(), t.getSlaDeadline(), seconds, total, seconds < 0);
		} catch (Exception e) {
			System.err.println(e.getMessage());
			return null;
		}
	}
 
	/**
	 * Live list of SLA-breached tickets for the ITSM Manager "Breach Analysis" page.
	 *
	 * BUG FIX: that page was fed by a separate SLA-evaluation table that knows
	 * nothing about the real tickets, so tickets shown as breached on the support
	 * dashboard never appeared there and no breach time was displayed. Breach is
	 * now derived the same way the support dashboard does it — slaDeadline vs now
	 * (or the persisted flag) — and each row carries the breach time
	 * (= the SLA deadline that was missed) and how long it has been overdue.
	 */
	@Transactional(readOnly = true)
	public List<Map<String, Object>> getSlaBreaches() {
		LocalDateTime now = LocalDateTime.now();
		List<Map<String, Object>> out = new ArrayList<>();
		for (Ticket t : ticketRepository.findAll()) {
			if (Boolean.TRUE.equals(t.getDraft())) continue;
			TicketStatus st = t.getStatus();
			if (st == TicketStatus.CLOSED || st == TicketStatus.CANCELLED || st == TicketStatus.REJECTED
					|| st == TicketStatus.DRAFT || st == TicketStatus.RESOLVED) continue;
			LocalDateTime deadline = t.getSlaDeadline();
			LocalDateTime ref = (Boolean.TRUE.equals(t.getSlaPaused()) && t.getSlaPauseTime() != null)
					? t.getSlaPauseTime() : now;
			boolean breached = Boolean.TRUE.equals(t.getSlaBreached())
					|| (deadline != null && deadline.isBefore(ref));
			if (!breached) continue;

			Map<String, Object> m = new java.util.LinkedHashMap<>();
			m.put("ticketId", t.getTicketId());
			m.put("ticketNumber", t.getTicketNumber());
			m.put("subject", t.getSubject());
			m.put("priority", t.getPriority() != null ? t.getPriority().name() : null);
			m.put("status", st != null ? st.name() : null);
			m.put("assigneeName", t.getAssigneeName());
			m.put("requesterName", t.getRequesterName());
			m.put("slaStartTime", t.getSlaStartTime());
			m.put("slaDeadline", deadline);
			m.put("breachTime", deadline);
			m.put("overdueMinutes", deadline != null
					? Math.max(0, java.time.Duration.between(deadline, ref).toMinutes()) : 0L);
			out.add(m);
		}
		// most recently breached first
		out.sort((a, b) -> {
			LocalDateTime da = (LocalDateTime) a.get("breachTime");
			LocalDateTime db = (LocalDateTime) b.get("breachTime");
			if (da == null && db == null) return 0;
			if (da == null) return 1;
			if (db == null) return -1;
			return db.compareTo(da);
		});
		return out;
	}

	/*
	 * ========================================================= HELPERS
	 * =========================================================
	 */
	private Ticket findTicketOrThrow(Long id) {
		return ticketRepository.findById(id)
				.orElseThrow(() -> new ResourceNotFoundException("Ticket not found: " + id));
	}
 
	/**
	 * BUG FIX — SLA Countdown accuracy.
	 *
	 * Previously the SLA deadline was computed purely from this service's own
	 * hardcoded/property-driven hours (sla.hours.LOW/MEDIUM/HIGH), which never
	 * reflected whatever an ITSM Manager actually configured in the SLA
	 * Management Policy screen (SlaManagementPage.jsx → user-service
	 * SlaAdminController → sla_policies table). That's why the countdown
	 * shown to support personnel didn't match the configured policy.
	 *
	 * Now: fetch the *active* policy for this priority from user-service and
	 * use its resolutionTimeMinutes as the single source of truth. The old
	 * local values are kept ONLY as a last-resort fallback so ticket creation
	 * doesn't hard-fail if user-service is briefly unreachable — but that path
	 * is logged loudly so it's never silently wrong.
	 */
	private long resolutionMinutesFor(Priority p) {
		// Single source of truth: the SLA Management Policy (see SlaPolicyResolver).
		// Local hours are only the last-resort fallback if the policy is unreachable.
		return slaPolicyResolver.resolutionMinutes(p, slaHoursFor(p) * 60L);
	}

	private Long asLong(Object o) {
		if (o instanceof Number n) return n.longValue();
		if (o instanceof String s && !s.isBlank()) {
			try { return Long.parseLong(s.trim()); } catch (NumberFormatException ignored) { }
		}
		return null;
	}

	/** Last-resort fallback only — see {@link #resolutionMinutesFor(Priority)}. */
	private int slaHoursFor(Priority p) {
		return switch (p) {
		case LOW -> slaLow;
		case MEDIUM -> slaMedium;
		case HIGH -> slaHigh;
		};
	}
 
	private String generateTicketNumber() {
		return String.format("TKT-%s-%04d", LocalDateTime.now().getYear(), ticketSeq.incrementAndGet() % 10000);
	}
 
	/*
	 * ========================================================= ✅ HISTORY METHODS
	 * (FIXED) =========================================================
	 */
 
	private void recordHistory(Ticket t, TicketStatus status, String msg, Long userId, String userName) {
	    try {
	        TicketHistory h = new TicketHistory();
	        h.setTicketId(t.getTicketId());
	        h.setStatus(status);
	        h.setRemarks(msg);
	        h.setChangedBy(userId != null ? userId : 0L);
	        h.setChangedByName(userName != null ? userName : "System");
	        h.setCreatedAt(LocalDateTime.now());
	        historyRepository.save(h);
	    } catch (Exception e) {
	        System.err.println("[WARN] History write failed for ticket "
	                + t.getTicketId() + ": " + e.getMessage());
	    }
	}
 
	// ✅ Backward compatibility
	private void recordHistory(Ticket t, TicketStatus status, String msg) {
		recordHistory(t, status, msg, 0L, "System");
	}
 
	public TicketResponse pauseTicket(Long id, UpdateTicketStatusRequest req) {
 
		Ticket t = findTicketOrThrow(id);
 
		if (Boolean.TRUE.equals(t.getSlaPaused())) {
			throw new BadRequestException("Ticket SLA is already paused");
		}
 
		// Hold reason supplied by the support person; defaulted for backward compatibility
		String reason = (req.getReason() != null && !req.getReason().trim().isEmpty())
				? req.getReason().trim()
				: "No reason provided";
 
		t.setSlaPaused(true);
		t.setSlaPauseTime(LocalDateTime.now());
		t.setHoldReason(reason);
		t.setStatus(TicketStatus.ON_HOLD);
 
		Ticket saved = ticketRepository.save(t);
 
		// Add user tracking; reason recorded in history for audit and on the ticket
		// itself so an ITSM Manager can view why the ticket is on hold.
		recordHistory(saved, saved.getStatus(), "SLA paused. Reason: " + reason, req.getChangedById(),
				req.getChangedBy());
 
		return TicketResponse.from(saved, List.of(), List.of(), List.of(), List.of(), null);
	}
 
	public TicketResponse resumeTicket(Long id, UpdateTicketStatusRequest req) {
 
		Ticket t = findTicketOrThrow(id);
 
		if (!Boolean.TRUE.equals(t.getSlaPaused())) {
			throw new BadRequestException("Ticket SLA is not paused");
		}
 
		LocalDateTime now = LocalDateTime.now();
 
		// CALCULATE PAUSED DURATION
		long pausedSeconds = java.time.Duration.between(t.getSlaPauseTime(), now).getSeconds();
 
		// ADD paused duration to the deadline so the timer effectively resumes
		// from the exact point where it was held (elapsed hold time doesn't count).
		if (t.getSlaDeadline() != null) {
			t.setSlaDeadline(t.getSlaDeadline().plusSeconds(pausedSeconds));
		}
 
		String previousHoldReason = t.getHoldReason();
 
		t.setSlaPaused(false);
		t.setSlaResumeTime(now);
		t.setStatus(TicketStatus.IN_PROGRESS);
 
		Ticket saved = ticketRepository.save(t);
 
		String remarks = (previousHoldReason != null && !previousHoldReason.isEmpty())
				? "SLA resumed. Previous hold reason: " + previousHoldReason
				: "SLA resumed";
		recordHistory(saved, saved.getStatus(), remarks, req.getChangedById(), req.getChangedBy());
 
		return TicketResponse.from(saved, List.of(), List.of(), List.of(), List.of(), null);
	}
 
	/*
	 * ========================================================= GET ALL TICKETS ✅
	 * (MISSING - ADD THIS)
	 * =========================================================
	 */
	public List<TicketResponse> getAllTickets() {
 
		List<Ticket> tickets = ticketRepository.findAll();
 
		List<TicketResponse> response = new ArrayList<>();
 
		for (Ticket ticket : tickets) {
 
			List<TicketComment> comments = commentRepository.findByTicketIdOrderByCreatedAtAsc(ticket.getTicketId());
 
			List<TicketAttachments> attachments = attachmentRepository.findByTicketId(ticket.getTicketId());
 
			List<TicketQueue> queue = queueRepository.findByTicketId(ticket.getTicketId());
 
			TicketItemTimePeriod timePeriod = timePeriodRepository.findByTicketId(ticket.getTicketId());
 
			response.add(TicketResponse.from(ticket, attachments, comments, queue, queue, // approvals
					timePeriod));
		}
 
		return response;
	}
 
	/*
	 * ========================================================= MY TICKETS ✅
	 * =========================================================
	 */
	@Transactional(readOnly = true)
	public List<TicketResponse> getMyTickets(Long userId) {
 
		return ticketRepository.findByUserIdOrderByUpdatedAtDesc(userId).stream()
				.map(ticket -> TicketResponse.from(ticket, List.of(), // attachments not needed
						List.of(), // comments
						List.of(), // queue
						List.of(), // approvals
						null))
				.toList();
	}
 
	/*
	 * ========================================================= ASSIGNED TICKETS ✅
	 * =========================================================
	 */
	@Transactional(readOnly = true)
	public List<TicketResponse> getAssignedTickets(Long assigneeId) {
 
		return ticketRepository.findByAssigneeIdOrderByUpdatedAtDesc(assigneeId).stream()
				.map(ticket -> TicketResponse.from(ticket, List.of(), // attachments
						List.of(), // comments
						List.of(), // queue
						List.of(), // approvals
						null))
				.toList();
	}
 
	public String getNameByAssigneeId(long id) {
		return ticketRepository.getAssigneeName(id);
	}
 
	/*
	 * ========================================================= CANCEL TICKET (End
	 * user can cancel only OPEN tickets)
	 * =========================================================
	 */
	public TicketResponse cancelTicket(Long id, CancelTicketRequest req) {
 
		Ticket ticket = findTicketOrThrow(id);
 
		if (ticket.getStatus() != TicketStatus.OPEN) {
			throw new BadRequestException("Only tickets with status OPEN can be cancelled");
		}
 
		ticket.setStatus(TicketStatus.CANCELLED);
		ticket.setResolutionNotes(req.getReason());
 
		Ticket saved = ticketRepository.save(ticket);
 
		recordHistory(saved, TicketStatus.CANCELLED, "Ticket cancelled by user. Reason: " + req.getReason(),
				req.getCancelledById(), req.getCancelledBy());
 
		return TicketResponse.from(saved, List.of(), List.of(), List.of(), List.of(), null);
	}
 
	/*
	 * ========================================================= MARK REJECTED
	 * Called by approval-service when L1 / L2 / Resource Owner rejects the ticket.
	 * approval-service already writes the REJECTED history row, so none is added here.
	 * =========================================================
	 */
	public TicketResponse markRejected(Long id, String remarks) {
		Ticket ticket = findTicketOrThrow(id);
		ticket.setStatus(TicketStatus.REJECTED);
		if (remarks != null && !remarks.isBlank()) {
			ticket.setResolutionNotes(remarks);
		}
		ticket.setUpdatedAt(LocalDateTime.now());
		Ticket saved = ticketRepository.save(ticket);
		return TicketResponse.from(saved, List.of(), List.of(), List.of(), List.of(), null);
	}

	// toggle on
	public boolean updateAllowUserReply(Long id, Boolean allow) {
 
		Ticket ticket = findTicketOrThrow(id);
 
		ticket.setAllowUserReply(allow);
 
		ticketRepository.save(ticket);
 
		return ticket.isAllowUserReply();
	}
 
	public boolean allowUserReply(Long id) {
		Ticket ticket = findTicketOrThrow(id);
 
		return ticket.isAllowUserReply();
	}
}