package com.relevantz.ticketservice.service.impl;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;
import java.util.stream.Collectors;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

import com.relevantz.ticketservice.client.ApprovalClient;
import com.relevantz.ticketservice.event.EmailEventType;
import com.relevantz.ticketservice.kafka.EmailEventProducer;
import com.relevantz.ticketservice.client.MasterDataClient;
import com.relevantz.ticketservice.client.RmoClient;
import com.relevantz.ticketservice.client.ServiceCatalogClient;
import com.relevantz.ticketservice.client.UserServiceClient;
import com.relevantz.ticketservice.dto.CreateTicketRequest;
import com.relevantz.ticketservice.dto.InitiateApprovalRequest;
import com.relevantz.ticketservice.dto.QueueResponse;
import com.relevantz.ticketservice.dto.SubmitTicketRequest;
import com.relevantz.ticketservice.dto.TicketResponse;
import com.relevantz.ticketservice.exception.ResourceNotFoundException;
import com.relevantz.ticketservice.model.ApprovalLevel;
import com.relevantz.ticketservice.model.ApprovalStatus;
import com.relevantz.ticketservice.model.Ticket;
import com.relevantz.ticketservice.model.TicketAttachments;
import com.relevantz.ticketservice.model.TicketHistory;
import com.relevantz.ticketservice.model.TicketMode;
import com.relevantz.ticketservice.model.TicketQueue;
import com.relevantz.ticketservice.model.TicketStatus;
import com.relevantz.ticketservice.repository.TicketAccessPeriodRepository;
import com.relevantz.ticketservice.repository.TicketAttachmentRepository;
import com.relevantz.ticketservice.repository.TicketHistoryRepository;
import com.relevantz.ticketservice.repository.TicketQueueRepository;
import com.relevantz.ticketservice.repository.TicketRepository;
import com.relevantz.ticketservice.rules.TicketDecisionFacts;
import com.relevantz.ticketservice.rules.TicketDecisionService;
import com.relevantz.ticketservice.service.OurTicketService;

@Service
@Transactional
public class OurTicketServiceImpl implements OurTicketService {

	private static final Logger log = LoggerFactory.getLogger(OurTicketServiceImpl.class);
	private static final String FALLBACK_EMAIL = "user@company.com";

	// ✅ The monitored inbox that acknowledgment reply emails go to (same one polled by AckEmailPollService)
	@Value("${email.imap.username}")
	private String ackInboxAddress;

	private final TicketRepository ticketRepo;
	private final TicketQueueRepository queueRepo;
	private final TicketHistoryRepository historyRepo;
	private final TicketAttachmentRepository attachmentRepo;
	private final MasterDataClient masterClient;
	private final RmoClient rmoClient;
	private final ApprovalClient approvalClient;
	private final EmailEventProducer emailEventProducer;
	private final UserServiceClient userServiceClient;
	private final ServiceCatalogClient catalogClient;
    private final TicketAccessPeriodRepository accessPeriodRepo;
	private final TicketDecisionService ticketDecisionService;
	private final com.relevantz.ticketservice.service.SlaPolicyResolver slaPolicyResolver;

	public OurTicketServiceImpl(TicketRepository ticketRepo, TicketQueueRepository queueRepo,
			TicketHistoryRepository historyRepo, TicketAttachmentRepository attachmentRepo,
			MasterDataClient masterClient, RmoClient rmoClient, ApprovalClient approvalClient, EmailEventProducer emailEventProducer,
			UserServiceClient userServiceClient, ServiceCatalogClient catalogClient,TicketAccessPeriodRepository accessPeriodRepo,
			TicketDecisionService ticketDecisionService,
			com.relevantz.ticketservice.service.SlaPolicyResolver slaPolicyResolver) {
		this.slaPolicyResolver = slaPolicyResolver;
		this.ticketRepo = ticketRepo;
		this.queueRepo = queueRepo;
		this.historyRepo = historyRepo;
		this.attachmentRepo = attachmentRepo;
		this.masterClient = masterClient;
		this.rmoClient = rmoClient;
		this.approvalClient = approvalClient;
		this.emailEventProducer = emailEventProducer;
		this.userServiceClient = userServiceClient;
		this.catalogClient = catalogClient;
		this.accessPeriodRepo=accessPeriodRepo;
		this.ticketDecisionService = ticketDecisionService;
	}

	/*
	 * ========================================================= SAVE DRAFT
	 * =========================================================
	 */
	@Override
	public TicketResponse saveDraft(CreateTicketRequest req) {
		Ticket ticket = buildTicket(req);
		ticket.setStatus(TicketStatus.DRAFT); // was OPEN — drafts must not look like live tickets
		ticket.setDraft(true);
		enrichCatalogNames(ticket);
		Ticket saved = ticketRepo.save(ticket);
		saveAttachment(saved.getTicketId(), req);
		saveAccessPeriod(saved.getTicketId(),req);
		history(saved, "Draft saved");
		return toResponse(saved);
	}

	/*
	 * ========================================================= CREATE AND SUBMIT
	 * =========================================================
	 */
	@Override
	public TicketResponse createAndSubmit(CreateTicketRequest req) {
		Ticket ticket = buildTicket(req);
		ticket.setStatus(TicketStatus.OPEN);
		ticket.setDraft(false);
		enrichCatalogNames(ticket);
		Ticket saved = ticketRepo.save(ticket);

		saveAttachment(saved.getTicketId(), req);
		saveAccessPeriod(saved.getTicketId(),req);
		createQueue(saved);
		triggerApproval(saved);

		String email = resolveEmail(saved.getUserId());
		sendEmail(email, "Ticket Submitted — " + saved.getTicketNumber(),
				"Dear " + saved.getRequesterName() + ",\n\n" + "Your ticket " + saved.getTicketNumber()
						+ " has been submitted.\n" + "Subject: " + saved.getSubject() + "\n\n"
						+ "Pending L1 approval.\n\nServiceEverZ Team",
				EmailEventType.TICKET_CREATED, saved.getTicketId(), saved.getTicketNumber());

		history(saved, "Submitted — pending L1 approval");
		return toResponse(saved);
	}

	/*
	 * ========================================================= SUBMIT DRAFT
	 * =========================================================
	 */
	@Override
	public TicketResponse submitDraft(SubmitTicketRequest req) {
		Ticket ticket = ticketRepo.findById(req.getTicketId())
				.orElseThrow(() -> new RuntimeException("Ticket not found: " + req.getTicketId()));
		ticket.setStatus(TicketStatus.OPEN);
		ticket.setDraft(false);
		enrichCatalogNames(ticket); // fill any missing type/category/sub-category ids (feedback needs them)
		ticket.setUpdatedAt(LocalDateTime.now(ZoneOffset.UTC));
		// BUG FIX: the SLA clock must start when the draft is SUBMITTED (not when it
		// was first saved), using the configured SLA Management Policy.
		LocalDateTime slaNow = LocalDateTime.now();
		ticket.setSlaStartTime(slaNow);
		ticket.setSlaDeadline(slaPolicyResolver.deadlineFor(slaNow, ticket.getPriority(),
				ticketDecisionService.evaluate(ticket.getPriority(), ticket.getItemName()).getSlaHours() * 60L));
		ticket.setSlaBreached(false);
		Ticket saved = ticketRepo.save(ticket);

		createQueue(saved);
		triggerApproval(saved);

		String email = resolveEmail(saved.getUserId());
		sendEmail(email, "Draft Submitted — " + saved.getTicketNumber(),
				"Dear " + saved.getRequesterName() + ",\n\nYour draft ticket " + saved.getTicketNumber()
						+ " has been submitted — pending L1 approval.\n\nServiceEverZ Team",
				EmailEventType.TICKET_DRAFT_SUBMITTED, saved.getTicketId(), saved.getTicketNumber());

		history(saved, "Draft submitted — pending L1 approval");
		return toResponse(saved);
	}

	/*
	 * ========================================================= GET TICKETS BY USER
	 * =========================================================
	 */
	@Override
	@Transactional(readOnly = true)
	public List<TicketResponse> getTicketsByUser(Long userId) {
		return ticketRepo.findByUserIdOrderByUpdatedAtDesc(userId).stream().map(t -> {
			TicketResponse r = toResponse(t);
			List<TicketQueue> queue = queueRepo.findByTicketId(t.getTicketId());
			r.setQueue(queue.stream().map(QueueResponse::from).toList());
			// Full approval detail fetched per-ticket via getTicketById (approval-service)
			r.setApprovals(List.of());
			return r;
		}).collect(Collectors.toList());
	}

	/*
	 * ========================================================= PRIVATE: Enrich
	 * category/subcategory/item names from service-catalog
	 * =========================================================
	 */
	private void enrichCatalogNames(Ticket t) {
		// FIX: besides names, also fill the hierarchy ids (item -> sub-category -> category
		// -> service type). The UI never sent typeId and drafts could lose the sub-category
		// id, which broke draft editing and feedback-template matching. Every lookup is
		// best-effort and short-timeout: a slow/unavailable catalog must never fail a save.

		// 1) Item -> item name + sub-category / category ids when missing
		if (t.getItemId() != null && (isBlankStr(t.getItemName()) || t.getSubCategoryId() == null
				|| t.getCategoryId() == null)) {
			try {
				Map<String, Object> item = catalogClient.getServiceById(t.getItemId());
				if (item != null) {
					if (isBlankStr(t.getItemName())) {
						String name = strMapVal(item, "name");
						if (name != null) {
							t.setItemName(name);
						}
					}
					if (t.getSubCategoryId() == null) {
						t.setSubCategoryId(toLong(item.get("subcategoryId")));
					}
					if (t.getCategoryId() == null) {
						t.setCategoryId(toLong(item.get("categoryId")));
					}
				}
			} catch (Exception e) {
				log.warn("Could not fetch item for id={}: {}", t.getItemId(), e.getMessage());
			}
		}

		// 2) Category -> category name + service type id
		if (t.getCategoryId() != null && (isBlankStr(t.getCategoryName()) || t.getTypeId() == null)) {
			try {
				Map<String, Object> cat = catalogClient.getCategoryById(t.getCategoryId());
				if (cat != null) {
					if (isBlankStr(t.getCategoryName())) {
						String name = strMapVal(cat, "name");
						if (name != null) {
							t.setCategoryName(name);
						}
					}
					if (t.getTypeId() == null) {
						t.setTypeId(toLong(cat.get("serviceTypeId")));
					}
				}
			} catch (Exception e) {
				log.warn("Could not fetch category for id={}: {}", t.getCategoryId(), e.getMessage());
			}
		}

		// 3) Sub-category -> name
		if (isBlankStr(t.getSubCategoryName()) && t.getSubCategoryId() != null) {
			try {
				Map<String, Object> sub = catalogClient.getSubcategoryById(t.getSubCategoryId());
				String name = strMapVal(sub, "name");
				if (name != null) {
					t.setSubCategoryName(name);
				}
			} catch (Exception e) {
				log.warn("Could not fetch subcategory name for id={}: {}", t.getSubCategoryId(), e.getMessage());
			}
		}
	}

	private static boolean isBlankStr(String s) {
		return s == null || s.isBlank();
	}

	/*
	 * ========================================================= PRIVATE: Build
	 * Ticket entity from request
	 * =========================================================
	 */
	private Ticket buildTicket(CreateTicketRequest req) {
		Ticket t = new Ticket();
		t.setTicketNumber("INC-" + System.currentTimeMillis() + "-" + ThreadLocalRandom.current().nextInt(100, 999));

		Long requesterId = req.getEffectiveRequesterId();
		t.setUserId(requesterId);
		t.setRequesterName(req.getEffectiveRequesterName());
		t.setCreatedBy(requesterId);
		t.setUpdatedBy(requesterId);

		t.setTypeId(req.getTypeId());
		t.setTypeName(req.getTypeName());
		t.setCategoryId(req.getCategoryId() != null ? req.getCategoryId().longValue() : null);
		t.setCategoryName(req.getCategory()); // may be null if frontend only sent ID
		t.setSubCategoryId(req.getSubCategoryId() != null ? req.getSubCategoryId().longValue() : null);
		t.setSubCategoryName(req.getSubCategory());
		t.setItemId(req.getItemId() != null ? req.getItemId().longValue() : null);
		t.setItemName(req.getItem());
		t.setPriorityId(req.getPriorityId() != null ? req.getPriorityId().longValue() : null);

		t.setPriority(req.getEffectivePriority());
		t.setSubject(req.getSubject());
		t.setDescription(req.getDescription());
		t.setLocation(req.getLocation());
		t.setMobileNumber(req.getMobileNumber());
		t.setProjectId(req.getProjectId());
		t.setAssetId(req.getAssetId());
		t.setMode(TicketMode.PORTAL);

		TicketDecisionFacts decision = ticketDecisionService.evaluate(t.getPriority(), req.getItem());
		t.setRequiresResourceApproval(decision.isRequiresResourceApproval());
		log.info("Ticket item='{}', requiresResourceApproval={}", req.getItem(), decision.isRequiresResourceApproval());

		// BUG FIX (SLA countdown): the deadline used to come from the Drools rule's
		// hard-coded hours (8/24/72) and from a UTC "now" while everything that
		// reads it uses local time. It is now start + the SLA Management Policy
		// configured by the ITSM Manager (e.g. LOW = 4h -> exactly 4:00:00), on
		// the same clock as the countdown. Rule hours remain only the fallback.
		LocalDateTime now = LocalDateTime.now();
		t.setSlaStartTime(now);
		t.setSlaDeadline(slaPolicyResolver.deadlineFor(now, t.getPriority(), decision.getSlaHours() * 60L));
		t.setSlaBreached(false);
		t.setAllowUserReply(false);

		return t;
	}

	/*
	 * ========================================================= PRIVATE: Save
	 * attachment =========================================================
	 */
//	private void saveAttachment(Long ticketId, CreateTicketRequest req) {
//		if (req.getAttachmentName() == null || req.getAttachmentName().isBlank()) {
//			return;
//		}
//		TicketAttachments a = new TicketAttachments();
//		a.setTicketId(ticketId);
//		a.setFilename(req.getAttachmentName());
//		a.setFile(req.getAttachmentName());
//		attachmentRepo.save(a);
//	}
	private void saveAttachment(Long ticketId, CreateTicketRequest req) {
	    if (req.getAttachmentName() == null || req.getAttachmentName().isBlank()) {
	        return;
	    }
	    if (req.getAttachmentBase64() == null || req.getAttachmentBase64().isBlank()) {
	        return;
	    }
	    TicketAttachments a = new TicketAttachments();
	    a.setTicketId(ticketId);
	    a.setFilename(req.getAttachmentName());
	    a.setFile(req.getAttachmentBase64());
	    a.setMimeType(req.getAttachmentMimeType());
	    a.setFileSizeBytes(req.getAttachmentSizeBytes());
	    attachmentRepo.save(a);
	}
	 
    private void saveAccessPeriod(Long ticketId, CreateTicketRequest req) {
    if (req.getAccessRequiredTill() == null) {
        return;
    }
    com.relevantz.ticketservice.model.TicketAccessPeriod ap =
        accessPeriodRepo.findByTicketId(ticketId).orElse(
            new com.relevantz.ticketservice.model.TicketAccessPeriod()
        );
    ap.setTicketId(ticketId);
    ap.setAccessRequiredTill(req.getAccessRequiredTill());
    accessPeriodRepo.save(ap);
    }
    
	/*
	 * ========================================================= PRIVATE: Create L1
	 * + L2 queue entries =========================================================
	 */
	private void createQueue(Ticket ticket) {
		if (!queueRepo.findByTicketId(ticket.getTicketId()).isEmpty()) {
			return;
		}

		// Fetch real L1/L2 manager IDs and names from RMO service
		String l1Name = "L1 Approver";
		String l2Name = "L2 Approver";
		Long l1Id = null;
		Long l2Id = null;
		Long roId = null;
		if (ticket.getProjectId() != null) {
			try {
				// RMO returns ProjectResponse directly (no ApiResponse wrapper)
				Map<String, Object> proj = rmoClient.getProjectById(ticket.getProjectId());
				if (proj != null) {
					l1Id = toLong(proj.get("l1ManagerId"));
					l2Id = toLong(proj.get("l2ManagerId"));
					roId = toLong(proj.get("resourceOwnerId"));
					log.warn("[RMO] projectId={} -> l1ManagerId={}, l2ManagerId={}, resourceOwnerId={}",
							ticket.getProjectId(), l1Id, l2Id, roId);
					if (l1Id != null) {
						String n = resolveUserName(l1Id);
						log.warn("[RMO] l1 resolvedName={}", n);
						if (n != null) {
							l1Name = n;

						}
					}
					if (l2Id != null) {
						String n = resolveUserName(l2Id);
						log.warn("[RMO] l2 resolvedName={}", n);
						if (n != null) {
							l2Name = n;

						}
					}
				}
			} catch (Exception e) {
				log.warn("Could not fetch project managers from RMO: {}", e.getMessage());
			}
		}

		// Which approval levels apply to this ticket is a rule-driven decision
		// (L1/L2 always required; RESOURCE_OWNER added when the resource-approval
		// rule fires for this item name) rather than hardcoded here. Evaluated in
		// one pass so the RESOURCE_OWNER rule sees the correct requiresResourceApproval
		// value from the same firing, not a stale one set after the fact.
		TicketDecisionFacts decision = ticketDecisionService.evaluate(ticket.getPriority(), ticket.getItemName());

		for (ApprovalLevel level : decision.getApprovalLevels()) {
			TicketQueue q = new TicketQueue();
			q.setTicketId(ticket.getTicketId());
			q.setApprovalLevel(level);
			q.setStatus(ApprovalStatus.PENDING);

			switch (level) {
			case L1 -> {
				q.setApproverName(l1Name);
				if (l1Id != null) {
					q.setApproverId(l1Id);
				}
			}
			case L2 -> {
				q.setApproverName(l2Name);
				if (l2Id != null) {
					q.setApproverId(l2Id);
				}
			}
			case RESOURCE_OWNER -> {
				String roName = "Resource Owner";
				if (roId != null) {
					String n = resolveUserName(roId);
					if (n != null) {
						roName = n;
					}
				}
				q.setApproverName(roName);
				if (roId != null) {
					q.setApproverId(roId);
				}
			}
			}
			queueRepo.save(q);
		}
	}

	/*
	 * ========================================================= PRIVATE: Trigger
	 * approval-service =========================================================
	 */
	@SuppressWarnings("unchecked")
	private void triggerApproval(Ticket ticket) {
		try {
			InitiateApprovalRequest req = new InitiateApprovalRequest();
			req.setTicketId(ticket.getTicketId());
			req.setProjectId(ticket.getProjectId());
			req.setCategoryId(ticket.getCategoryId() != null ? ticket.getCategoryId().intValue() : 1);
			req.setSubCategoryId(ticket.getSubCategoryId() != null ? ticket.getSubCategoryId().intValue() : 1);
			req.setRequiresResourceApproval(Boolean.TRUE.equals(ticket.getRequiresResourceApproval()));
			req.setRequesterName(ticket.getRequesterName());
			req.setRequesterEmail(resolveEmail(ticket.getUserId()));
			req.setTicketSubject(ticket.getSubject());
			req.setTicketNumber(ticket.getTicketNumber());

			// Fetch real L1/L2/RO details from RMO
			if (ticket.getProjectId() != null) {
				try {
					Map<String, Object> proj = rmoClient.getProjectById(ticket.getProjectId());
					if (proj != null) {
						Long l1Id = toLong(proj.get("l1ManagerId"));
						Long l2Id = toLong(proj.get("l2ManagerId"));
						Long roId = toLong(proj.get("resourceOwnerId"));
						log.warn("[APPROVAL] projectId={} -> l1={}, l2={}, ro={}", ticket.getProjectId(), l1Id, l2Id,
								roId);
						log.warn("[APPROVAL] l1Name={}, l2Name={}", resolveUserName(l1Id), resolveUserName(l2Id));

						req.setL1ApproverId(l1Id != null ? l1Id.toString() : "");
						req.setL1ApproverName(l1Id != null ? nvl(resolveUserName(l1Id), "L1 Approver") : "L1 Approver");
						req.setL1ApproverEmail(l1Id != null ? nvl(resolveEmail(l1Id), "") : "");

						req.setL2ApproverId(l2Id != null ? l2Id.toString() : "");
						req.setL2ApproverName(l2Id != null ? nvl(resolveUserName(l2Id), "L2 Approver") : "L2 Approver");
						req.setL2ApproverEmail(l2Id != null ? nvl(resolveEmail(l2Id), "") : "");

						if (Boolean.TRUE.equals(ticket.getRequiresResourceApproval())) {
							req.setResourceOwnerId(roId != null ? roId.toString() : "");
							req.setResourceOwnerName(
									roId != null ? nvl(resolveUserName(roId), "Resource Owner") : "Resource Owner");
							req.setResourceOwnerEmail(roId != null ? nvl(resolveEmail(roId), "") : "");
						}
					}
				} catch (Exception ex) {
					log.warn("Could not fetch RMO project details for approval trigger, ticket={}: {}",
							ticket.getTicketId(), ex.getMessage());
					req.setL1ApproverId("");
					req.setL1ApproverName("L1 Approver");
					req.setL1ApproverEmail("");
					req.setL2ApproverId("");
					req.setL2ApproverName("L2 Approver");
					req.setL2ApproverEmail("");
				}
			} else {
				req.setL1ApproverId("");
				req.setL1ApproverName("L1 Approver");
				req.setL1ApproverEmail("");
				req.setL2ApproverId("");
				req.setL2ApproverName("L2 Approver");
				req.setL2ApproverEmail("");
			}

			Object result = approvalClient.initiateApproval(req);

			if (result instanceof Map<?, ?> respMap) {
				Object dataObj = respMap.get("data");
				if (dataObj instanceof Map<?, ?> data) {
					updateQueueNames(ticket.getTicketId(), strVal(data, "l1ApproverName"),
							strVal(data, "l2ApproverName"), strVal(data, "l1ApproverId"), strVal(data, "l2ApproverId"));
				}
			}
		} catch (Exception ex) {
			log.warn("Approval trigger failed for ticket={}: {}", ticket.getTicketId(), ex.getMessage());
		}
	}

	private void updateQueueNames(Long ticketId, String l1Name, String l2Name, String l1IdStr, String l2IdStr) {
		if (l1Name == null && l2Name == null) {
			return;
		}
		List<TicketQueue> queue = queueRepo.findByTicketId(ticketId);
		for (TicketQueue q : queue) {
			if (q.getApprovalLevel() == ApprovalLevel.L1 && l1Name != null && !l1Name.isBlank()) {
				q.setApproverName(l1Name);
				if (l1IdStr != null && !l1IdStr.isBlank()) {
					try {
						q.setApproverId(Long.parseLong(l1IdStr));
					} catch (Exception ignored) {
					}
				}
			} else if (q.getApprovalLevel() == ApprovalLevel.L2 && l2Name != null && !l2Name.isBlank()) {
				q.setApproverName(l2Name);
				if (l2IdStr != null && !l2IdStr.isBlank()) {
					try {
						q.setApproverId(Long.parseLong(l2IdStr));
					} catch (Exception ignored) {
					}
				}
			}
			queueRepo.save(q);
		}
	}

	/*
	 * ========================================================= PRIVATE helpers
	 * =========================================================
	 */
	// private TicketResponse toResponse(Ticket t) {
	// 	List<TicketQueue> q = queueRepo.findByTicketId(t.getTicketId());
	// 	return TicketResponse.from(t, List.of(), List.of(), q, q, null);
	// }
	// private TicketResponse toResponse(Ticket t) {
    // List<TicketQueue> q = queueRepo.findByTicketId(t.getTicketId());
    // TicketResponse r = TicketResponse.from(t, List.of(), List.of(), q, q, null);
    // accessPeriodRepo.findByTicketId(t.getTicketId()).ifPresent(ap ->
    //     r.setAccessRequiredTill(ap.getAccessRequiredTill())
    // );
    // return r;
    // }
  
   private TicketResponse toResponse(Ticket t) {
    List<TicketQueue> q = queueRepo.findByTicketId(t.getTicketId());
    TicketResponse r = TicketResponse.from(t, List.of(), List.of(), q, q, null);
    accessPeriodRepo.findByTicketId(t.getTicketId())
        .ifPresent(ap -> r.setAccessRequiredTill(ap.getAccessRequiredTill()));
    return r;
    }
   
	private void history(Ticket t, String msg) {
		TicketHistory h = new TicketHistory();
		h.setTicketId(t.getTicketId());
		h.setStatus(t.getStatus());
		h.setRemarks(msg);
		h.setChangedBy(0L);
		h.setChangedByName("System");
		historyRepo.save(h);
	}

	// ✅ FIX: Overload that records the actual actor (support person / end user)
	private void history(Ticket t, String msg, Long actorId, String actorName) {
		TicketHistory h = new TicketHistory();
		h.setTicketId(t.getTicketId());
		h.setStatus(t.getStatus());
		h.setRemarks(msg);
		h.setChangedBy(actorId != null ? actorId : 0L);
		h.setChangedByName(actorName != null && !actorName.isBlank() ? actorName : "System");
		historyRepo.save(h);
	}

	@SuppressWarnings("unchecked")
	private String resolveEmail(Long userId) {
		if (userId == null) {
			return FALLBACK_EMAIL;
		}

		// Try RMO user endpoint first — same DB as L1/L2 managers

		try {
			Map<String, Object> body = userServiceClient.getUserById(userId);
			if (body != null) {
				Object email = body.get("email");
				if (email instanceof String s && !s.isBlank()) {
					return s;
				}
			}
		} catch (Exception ex) {
			log.warn("user-service email lookup failed for userId={}: {}", userId, ex.getMessage());
		}

		return FALLBACK_EMAIL;
	}

	@SuppressWarnings("unchecked")
	private String resolveUserName(Long userId) {
		if (userId == null) {
			return null;
		}

		// Try RMO user endpoint first — L1/L2 managers are registered in the same DB
		try {
			Map<String, Object> body = userServiceClient.getUserById(userId);
			if (body != null) {
				String first = strMapVal(body, "firstName");
				String last = strMapVal(body, "lastName");
				if (first != null || last != null) {
					return ((first != null ? first : "") + " " + (last != null ? last : "")).trim();
				}
				String full = strMapVal(body, "fullName");
				if (full != null) {
					return full;
				}
			}
		} catch (Exception e) {
			log.warn("user-service name lookup failed for userId={}: {}", userId, e.getMessage());
		}

		return null;
	}

	@SuppressWarnings("unchecked")
	private Map<String, Object> extractData(Map<String, Object> resp) {
		if (resp == null) {
			return null;
		}
		if (resp.get("data") instanceof Map) {
			return (Map<String, Object>) resp.get("data");
		}
		return resp;
	}

	private String strMapVal(Map<?, ?> m, String key) {
		if (m == null) {
			return null;
		}
		Object v = m.get(key);
		return v instanceof String s && !s.isBlank() ? s : null;
	}

	// Back-compat overloads for call sites that don't (yet) tag a specific
	// lifecycle event — published as GENERIC so nothing silently stops sending.
	private void sendEmail(String to, String subject, String body) {
		sendEmail(to, subject, body, EmailEventType.GENERIC, null, null);
	}

	private void sendHtmlEmail(String to, String subject, String htmlBody) {
		sendHtmlEmail(to, subject, htmlBody, EmailEventType.GENERIC, null, null);
	}

	// Publishes to Kafka instead of calling mail-service synchronously over
	// Feign — a broker hiccup must never roll back the ticket transaction that
	// triggered the email, so failures here are only logged (same contract the
	// old Feign-based sendEmail/sendHtmlEmail already had).
	private void sendEmail(String to, String subject, String body, EmailEventType eventType, Long ticketId,
			String ticketNumber) {
		try {
			emailEventProducer.publish(eventType, to, subject, body, false, ticketId, ticketNumber);
		} catch (Exception ex) {
			log.warn("Failed to publish email event {} to {}: {}", eventType, to, ex.getMessage());
		}
	}

	private void sendHtmlEmail(String to, String subject, String htmlBody, EmailEventType eventType, Long ticketId,
			String ticketNumber) {
		try {
			emailEventProducer.publish(eventType, to, subject, htmlBody, true, ticketId, ticketNumber);
		} catch (Exception ex) {
			log.warn("Failed to publish HTML email event {} to {}: {}", eventType, to, ex.getMessage());
		}
	}

	// mailto: links need %20 for spaces, not "+" — java.net.URLEncoder gives "+", so fix it up
	private String urlEncode(String value) {
		try {
			return java.net.URLEncoder.encode(value, java.nio.charset.StandardCharsets.UTF_8)
					.replace("+", "%20");
		} catch (Exception ex) {
			return value;
		}
	}

	private String strVal(Map<?, ?> m, String k) {
		Object v = m.get(k);
		return v instanceof String s ? s : null;
	}

	private Long toLong(Object o) {
		if (o == null) {
			return null;
		}
		if (o instanceof Number n) {
			return n.longValue();
		}
		try {
			return Long.parseLong(o.toString());
		} catch (Exception e) {
			return null;
		}
	}

	private String nvl(String value, String fallback) {
		return (value != null && !value.isBlank()) ? value : fallback;
	}

	@Override
	public TicketResponse updateDraft(Long ticketId, CreateTicketRequest req) {
		Ticket ticket = ticketRepo.findById(ticketId)
				.orElseThrow(() -> new RuntimeException("Ticket not found: " + ticketId));
		if (!Boolean.TRUE.equals(ticket.getDraft())) {
			throw new RuntimeException("Only DRAFT tickets can be updated this way");
		}

		// Update only the fields the user can change — never touch SLA or status
		if (req.getProjectId() != null)
			ticket.setProjectId(req.getProjectId());
		if (req.getTypeId() != null)
			ticket.setTypeId(req.getTypeId());
		if (req.getTypeName() != null && !req.getTypeName().isBlank())
			ticket.setTypeName(req.getTypeName());
		if (req.getCategoryId() != null)
			ticket.setCategoryId(req.getCategoryId().longValue());
		if (req.getCategory() != null && !req.getCategory().isBlank())
			ticket.setCategoryName(req.getCategory());
		if (req.getSubCategoryId() != null)
			ticket.setSubCategoryId(req.getSubCategoryId().longValue());
		if (req.getSubCategory() != null && !req.getSubCategory().isBlank())
			ticket.setSubCategoryName(req.getSubCategory());
		if (req.getItemId() != null)
			ticket.setItemId(req.getItemId().longValue());
		if (req.getItem() != null && !req.getItem().isBlank())
			ticket.setItemName(req.getItem());
		if (req.getPriorityId() != null)
			ticket.setPriorityId(req.getPriorityId().longValue());
		if (req.getEffectivePriority() != null)
			ticket.setPriority(req.getEffectivePriority());
		if (req.getAssetId() != null)
			ticket.setAssetId(req.getAssetId());
		if (req.getSubject() != null)
			ticket.setSubject(req.getSubject());
		if (req.getDescription() != null)
			ticket.setDescription(req.getDescription());
		if (req.getLocation() != null)
			ticket.setLocation(req.getLocation());

		String mob = req.getMobileNumber();
		if (mob != null && mob.matches("^[6-9][0-9]{9}$"))
			ticket.setMobileNumber(mob);

		// Fill any ids/names the client didn't send (e.g. draft missing sub-category id)
		enrichCatalogNames(ticket);

		// Recalculate requiresResourceApproval based on updated item
		TicketDecisionFacts decision = ticketDecisionService.evaluate(ticket.getPriority(), ticket.getItemName());
		ticket.setRequiresResourceApproval(decision.isRequiresResourceApproval());

		// Fix SLA fields if they are null from original save (prevent constraint
		// errors)
		if (ticket.getSlaStartTime() == null)
			ticket.setSlaStartTime(LocalDateTime.now());
		if (ticket.getSlaDeadline() == null) {
			ticket.setSlaDeadline(slaPolicyResolver.deadlineFor(ticket.getSlaStartTime(), ticket.getPriority(),
					decision.getSlaHours() * 60L));
		}
		if (ticket.getSlaBreached() == null)
			ticket.setSlaBreached(false);
//        if (ticket.getAllowUserReply() == null)
//            ticket.setAllowUserReply(false);
		if (ticket.getRequiresResourceApproval() == null)
			ticket.setRequiresResourceApproval(false);
		if (ticket.getMode() == null)
			ticket.setMode(TicketMode.PORTAL);

		ticket.setUpdatedAt(LocalDateTime.now(ZoneOffset.UTC));

		try {
		    Ticket saved = ticketRepo.save(ticket);
		    // Save/replace attachment if a new one was provided
		    if (req.getAttachmentBase64() != null && !req.getAttachmentBase64().isBlank()) {
		        attachmentRepo.deleteByTicketId(saved.getTicketId());
		        saveAttachment(saved.getTicketId(), req);
		    }
		    saveAccessPeriod(saved.getTicketId(), req);
		    history(saved, "Draft updated");
		    return toResponse(saved);
		} catch (Exception ex) {
		    log.error("updateDraft failed for ticketId={}: {}", ticketId, ex.getMessage(), ex);
		    throw new RuntimeException("Failed to update draft: " + ex.getMessage());
		}
	}

	// =========================================================

	// RESOLVE TICKET — support stores resolution + emails user

	// =========================================================

	@Override

	public TicketResponse resolveTicket(Long ticketId, String resolutionMessage, Long supportPersonId, String supportPersonName) {
		Ticket ticket = ticketRepo.findById(ticketId)
	            .orElseThrow(() -> new RuntimeException("Ticket not found: " + ticketId));
	 
	    // ADD THIS GUARD
	    if (ticket.getStatus() == TicketStatus.RESOLVED
	            || ticket.getStatus() == TicketStatus.CLOSED
	            || ticket.getStatus() == TicketStatus.PENDING_USER_ACK) {
	        throw new RuntimeException("Ticket is already resolved or pending acknowledgement");
	    }
		ticket.setResolutionNotes(resolutionMessage);

		ticket.setStatus(TicketStatus.PENDING_USER_ACK);

		// ✅ One-time token for the no-login "Acknowledge" button in the email
		String ackToken = UUID.randomUUID().toString();
		ticket.setAcknowledgeToken(ackToken);

		ticket.setUpdatedAt(LocalDateTime.now(ZoneOffset.UTC));

		Ticket saved = ticketRepo.save(ticket);

		// ✅ FIX: Record support person name instead of hardcoded "System"
		String supportName = null;
		if (supportPersonId != null) {
			try {
				String email = resolveEmail(supportPersonId);
				// We don't have the name here, so resolve it via the same lookup
				// Use a best-effort approach: the email lookup returns the person's email;
				// for the history label we use what we can get.
				supportName = email;
			} catch (Exception ignored) {}
		}
		String actorName = (supportPersonName != null && !supportPersonName.isBlank())
				? supportPersonName
				: (supportName != null ? supportName : "Support Personnel");
		history(saved, "Resolved by support — awaiting user acknowledgement",
				supportPersonId, actorName);

		// Email the requester

		String requesterEmail = resolveEmail(saved.getUserId());

		String requesterName = saved.getRequesterName() != null ? saved.getRequesterName() : "User";

		// ✅ mailto: link — clicking it opens the user's own mail app with a pre-filled reply.
		// No browser, no web page is ever opened. Sending that reply is picked up by
		// AckEmailPollService, which flips the ticket to RESOLVED.
		// Subject stays readable; the "TICKET-ACK <token>" marker is what AckEmailPollService matches on.
		String ackSubject = "Acknowledgement of Resolution - Ticket " + saved.getTicketNumber()
				+ " [TICKET-ACK " + ackToken + "]";
		String ackBody = "I acknowledge the resolution of ticket " + saved.getTicketNumber() + ".";
		String ackLink = "mailto:" + ackInboxAddress
				+ "?subject=" + urlEncode(ackSubject)
				+ "&body=" + urlEncode(ackBody);

		String htmlBody =
				"<div style=\"font-family:Segoe UI,Arial,sans-serif;max-width:560px;margin:auto;\">"
				+ "<p>Dear " + requesterName + ",</p>"
				+ "<p>Your support ticket <b>" + saved.getTicketNumber() + "</b> has been resolved.</p>"
				+ "<div style=\"background:#f5f5f5;border-left:4px solid #2e7d32;padding:12px 16px;margin:16px 0;\">"
				+ "<b>Resolution message:</b><br>"
				+ resolutionMessage.replace("\n", "<br>")
				+ "</div>"
				+ "<p>If this resolves your issue, tap the button below — it opens your own mail app with a "
				+ "ready-made reply. Just hit Send. No login, no web page:</p>"
				+ "<table cellpadding=\"0\" cellspacing=\"0\" style=\"margin:20px 0;\"><tr>"
				+ "<td style=\"border:1px solid #c8c8c8;border-radius:4px;background:#fafafa;\">"
				+ "<a href=\"" + ackLink + "\" style=\"display:inline-block;padding:8px 20px;"
				+ "font-size:14px;color:#222;text-decoration:none;font-family:Segoe UI,Arial,sans-serif;\">"
				+ "<span style=\"color:#2e7d32;font-weight:bold;\">&#10003;</span>&nbsp;Acknowledge"
				+ "</a></td>"
				+ "</tr></table>"
				+ "<p style=\"font-size:13px;color:#666;\">If the issue persists, please log in to ServiceEverZ and reopen the ticket instead of clicking the button above.</p>"
				+ "<p>Thank you,<br>ServiceEverZ Support Team</p>"
				+ "</div>";

		sendHtmlEmail(requesterEmail,
				"Your Ticket Has Been Resolved — " + saved.getTicketNumber(),
				htmlBody,
				EmailEventType.TICKET_RESOLVED, saved.getTicketId(), saved.getTicketNumber());

		log.info("Ticket {} resolved by supportPersonId={}. Status=PENDING_USER_ACK", ticketId, supportPersonId);

		return toResponse(saved);

	}

	// =========================================================

	// USER ACKNOWLEDGE — user confirms resolution, emails support

	// =========================================================

	@Override

	public TicketResponse userAcknowledge(Long ticketId, Long userId) {

		Ticket ticket = ticketRepo.findById(ticketId)

				.orElseThrow(() -> new RuntimeException("Ticket not found: " + ticketId));

		if (ticket.getStatus() != TicketStatus.PENDING_USER_ACK) {

			throw new RuntimeException("Ticket is not pending user acknowledgement");

		}

		ticket.setStatus(TicketStatus.RESOLVED);
		ticket.setAcknowledgeToken(null);

		ticket.setUpdatedAt(LocalDateTime.now(ZoneOffset.UTC));

		Ticket saved = ticketRepo.save(ticket);

		// ✅ FIX: Record the requester's name in history instead of "System"
		String requesterLabel = saved.getRequesterName() != null && !saved.getRequesterName().isBlank()
				? saved.getRequesterName() : "End User";
		history(saved, "User acknowledged the resolution", saved.getUserId(), requesterLabel);

		notifyAssigneeOfAcknowledgement(saved);

		log.info("Ticket {} acknowledged by userId={}. Status=RESOLVED", ticketId, userId);

		return toResponse(saved);

	}

	// =========================================================
	// USER ACKNOWLEDGE VIA EMAIL LINK — one click, no login required
	// =========================================================
	@Override
	public TicketResponse acknowledgeByToken(String token) {

		if (token == null || token.isBlank()) {
			throw new RuntimeException("Missing acknowledgement token");
		}

		Ticket ticket = ticketRepo.findByAcknowledgeToken(token)
				.orElseThrow(() -> new RuntimeException("This acknowledgement link is invalid or has already been used."));

		if (ticket.getStatus() != TicketStatus.PENDING_USER_ACK) {
			throw new RuntimeException("This ticket has already been acknowledged.");
		}

		ticket.setStatus(TicketStatus.RESOLVED);
		ticket.setAcknowledgeToken(null); // single-use — invalidate immediately
		ticket.setUpdatedAt(LocalDateTime.now(ZoneOffset.UTC));

		Ticket saved = ticketRepo.save(ticket);

		String requesterLabel = saved.getRequesterName() != null && !saved.getRequesterName().isBlank()
				? saved.getRequesterName() : "End User";
		history(saved, "User acknowledged the resolution via email link", saved.getUserId(), requesterLabel);

		notifyAssigneeOfAcknowledgement(saved);

		log.info("Ticket {} acknowledged via email link. Status=RESOLVED", saved.getTicketId());

		return toResponse(saved);
	}

	// Shared by userAcknowledge() and acknowledgeByToken()
	private void notifyAssigneeOfAcknowledgement(Ticket saved) {
		if (saved.getAssigneeId() != null) {

			String supportEmail = resolveEmail(saved.getAssigneeId());

			String supportName = saved.getAssigneeName() != null ? saved.getAssigneeName() : "Support Personnel";

			sendEmail(supportEmail,

					"User Acknowledged — Ticket " + saved.getTicketNumber() + " Ready to Close",

					"Hello " + supportName + ",\n\n"

							+ "The end user has acknowledged your resolution for ticket "

							+ saved.getTicketNumber() + ".\n\n"

							+ "You may now close the ticket from your Support Dashboard.\n\n"

							+ "ServiceEverZ System",

					EmailEventType.TICKET_ACKNOWLEDGED, saved.getTicketId(), saved.getTicketNumber());

			log.info("Assignee {} notified of user acknowledgement for ticket {}", supportEmail, saved.getTicketId());

		}
	}
	
	@Override
    public void deleteDraft(Long ticketId) {
        Ticket ticket = ticketRepo.findById(ticketId)
            .orElseThrow(() -> new ResourceNotFoundException("Ticket not found: " + ticketId));
        if (!Boolean.TRUE.equals(ticket.getDraft())) {
            throw new RuntimeException("Only DRAFT tickets can be deleted");
        }
        ticketRepo.deleteById(ticketId);
    }

}
