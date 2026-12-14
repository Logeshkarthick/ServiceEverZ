package com.rvz.serviceeverz.service;

import java.time.LocalDateTime;
import java.util.List;
import java.util.stream.Collectors;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.rvz.serviceeverz.client.IncidentFeignClient;
import com.rvz.serviceeverz.client.UserFeignClient;
import com.rvz.serviceeverz.dto.request.AddNoteRequest;
import com.rvz.serviceeverz.dto.request.CreateProblemRequest;
import com.rvz.serviceeverz.dto.request.EditNoteRequest;
import com.rvz.serviceeverz.dto.request.LinkIncidentRequest;
import com.rvz.serviceeverz.dto.request.LinkIncidentsRequest;
import com.rvz.serviceeverz.dto.request.PermanentFixRequest;
import com.rvz.serviceeverz.dto.request.RcaRequest;
import com.rvz.serviceeverz.dto.request.ReopenProblemRequest;
import com.rvz.serviceeverz.dto.request.WorkaroundRequest;
import com.rvz.serviceeverz.dto.response.KnownErrorRecordResponse;
import com.rvz.serviceeverz.dto.response.ProblemNoteResponse;
import com.rvz.serviceeverz.dto.response.ProblemResponse;
import com.rvz.serviceeverz.dto.response.TrendingProblemResponse;
import com.rvz.serviceeverz.entity.KnownErrorRecord;
import com.rvz.serviceeverz.entity.Problem;
import com.rvz.serviceeverz.entity.ProblemCategory;
import com.rvz.serviceeverz.entity.ProblemIncidentLink;
import com.rvz.serviceeverz.entity.ProblemNote;
import com.rvz.serviceeverz.dto.response.ProblemAttachmentResponse;
import com.rvz.serviceeverz.enums.ProblemPriority;
import com.rvz.serviceeverz.enums.ProblemStatus;
import com.rvz.serviceeverz.exception.IncidentLinkNotFoundException;
import com.rvz.serviceeverz.exception.ProblemNotFoundException;
import com.rvz.serviceeverz.exception.ProblemNoteNotFoundException;
import com.rvz.serviceeverz.notification.ProblemNotificationService;
import com.rvz.serviceeverz.repository.KnownErrorRecordRepository;
import com.rvz.serviceeverz.repository.ProblemAttachmentRepository;
import com.rvz.serviceeverz.repository.ProblemCategoryRepository;
import com.rvz.serviceeverz.repository.ProblemIncidentLinkRepository;
import com.rvz.serviceeverz.repository.ProblemNoteRepository;
import com.rvz.serviceeverz.repository.ProblemRepository;
import com.rvz.serviceeverz.repository.ProblemSubCategoryRepository;
import com.rvz.serviceeverz.workflow.WorkflowEngineService;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Map;

@Service
public class ProblemServiceImpl implements ProblemService {
 
    private static final Logger log = LoggerFactory.getLogger(ProblemServiceImpl.class);
 
    private final ProblemRepository             problemRepo;
    private final ProblemCategoryRepository     categoryRepo;
    private final ProblemSubCategoryRepository  subCategoryRepo;
    private final ProblemIncidentLinkRepository linkRepo;
    private final KnownErrorRecordRepository    kerRepo;
    private final ProblemAttachmentRepository   attachmentRepo;
    private final ProblemNoteRepository         noteRepo;
    private final IncidentFeignClient           incidentClient;
    private final UserFeignClient               userClient;
    private final ProblemNotificationService    notifService;
    private final WorkflowEngineService         workflowEngineService;
 
    public ProblemServiceImpl(ProblemRepository problemRepo,
                              ProblemCategoryRepository categoryRepo,
                              ProblemSubCategoryRepository subCategoryRepo,
                              ProblemIncidentLinkRepository linkRepo,
                              KnownErrorRecordRepository kerRepo,
                              ProblemAttachmentRepository attachmentRepo,
                              ProblemNoteRepository noteRepo,
                              IncidentFeignClient incidentClient,
                              UserFeignClient userClient,
                              ProblemNotificationService notifService,
                              WorkflowEngineService workflowEngineService) {
        this.problemRepo     = problemRepo;
        this.categoryRepo    = categoryRepo;
        this.subCategoryRepo = subCategoryRepo;
        this.linkRepo        = linkRepo;
        this.kerRepo         = kerRepo;
        this.attachmentRepo  = attachmentRepo;
        this.noteRepo        = noteRepo;
        this.incidentClient  = incidentClient;
        this.userClient      = userClient;
        this.notifService    = notifService;
        this.workflowEngineService = workflowEngineService;
    }

    private static String correlationKey(Long problemId) {
        return "PROBLEM-" + problemId;
    }
 
    // ── Helpers ──────────────────────────────────────────────────
 
    private String resolveName(Long userId) {
        if (userId == null) return null;
        try {
            var resp = userClient.getUserName(userId);
            return (resp != null && resp.getData() != null) ? resp.getData() : "User #" + userId;
        } catch (Exception e) {
            log.warn("Could not resolve name for userId={}: {}", userId, e.getMessage());
            return "User #" + userId;
        }
    }
 
    private String resolveIncidentTitle(Long incidentId) {
        try {
            var resp = incidentClient.getIncidentTitle(incidentId);
            return (resp != null && resp.getData() != null) ? resp.getData() : "Incident #" + incidentId;
        } catch (Exception e) {
            log.warn("Could not resolve title for incidentId={}: {}", incidentId, e.getMessage());
            return "Incident #" + incidentId;
        }
    }
    private Long resolveManagerId(Long userId) {
        if (userId == null) return null;
        try {
            var response = userClient.getManagerId(userId);
            if (response != null && response.getData() != null) {
                return response.getData();
            }
            log.warn("Manager ID not found for userId={}", userId);
            return null;
        } catch (Exception e) {
            log.error("Failed to resolve managerId for userId={}: {}", userId, e.getMessage());
            return null;
        }
    }
     
    private ProblemResponse toResponse(Problem p) {
        ProblemResponse r = new ProblemResponse();
        r.setId(p.getId());
        r.setProblemNumber(p.getProblemNumber());
        r.setTitle(p.getTitle());
        r.setDescription(p.getDescription());
        r.setStatus(p.getStatus());
        r.setPriority(p.getPriority());
        r.setImpact(p.getImpact());
        r.setCiName(p.getCiName());
        r.setCreatedBySpId(p.getCreatedBySpId());
        r.setCreatedBySpName(resolveName(p.getCreatedBySpId()));
        r.setManagerId(p.getManagerId());
        r.setManagerName(resolveName(p.getManagerId()));
        if (p.getCategory() != null) {
            r.setCategoryId(p.getCategory().getId());
            r.setCategoryName(p.getCategory().getName());
        }
        if (p.getSubCategory() != null) {
            r.setSubCategoryId(p.getSubCategory().getId());
            r.setSubCategoryName(p.getSubCategory().getName());
        }
        r.setRootCause(p.getRootCause());
        r.setWorkaround(p.getWorkaround());
        r.setWorkaroundProvidedAt(p.getWorkaroundProvidedAt());
        r.setPermanentFix(p.getPermanentFix());
        r.setPermanentFixAppliedAt(p.getPermanentFixAppliedAt());
        r.setHasKnownErrorRecord(p.getHasKnownErrorRecord());
        r.setClosedAt(p.getClosedAt());
        r.setReopenedAt(p.getReopenedAt());
        r.setReopenCount(p.getReopenCount());
        r.setCreatedAt(p.getCreatedAt());
        r.setUpdatedAt(p.getUpdatedAt());
        List<ProblemResponse.LinkedIncidentDto> links = linkRepo.findAllByProblemId(p.getId())
            .stream().map(l -> {
                ProblemResponse.LinkedIncidentDto dto = new ProblemResponse.LinkedIncidentDto();
                dto.setLinkId(l.getId());
                dto.setIncidentId(l.getIncidentId());
                dto.setIncidentTitle(l.getIncidentTitle());
                dto.setNotes(l.getNotes());
                dto.setLinkedAt(l.getLinkedAt());
                return dto;
            }).collect(Collectors.toList());
        r.setLinkedIncidents(links);

        // Populate attachment metadata for all sections
        List<ProblemAttachmentResponse> attachments = attachmentRepo.findByProblemId(p.getId())
            .stream().map(a -> {
                ProblemAttachmentResponse ar = new ProblemAttachmentResponse();
                ar.setId(a.getId());
                ar.setProblemId(p.getId());
                ar.setProblemNumber(p.getProblemNumber());
                ar.setSection(a.getSection());
                ar.setOriginalFileName(a.getOriginalFileName());
                ar.setContentType(a.getContentType());
                ar.setFileSize(a.getFileSize());
                ar.setUploadedBySpId(a.getUploadedBySpId());
                ar.setUploadedAt(a.getUploadedAt());
                // downloadUrl is set by the controller layer
                return ar;
            }).collect(Collectors.toList());
        r.setAttachments(attachments);

        // Populate internal notes (US68/US69)
        List<ProblemNoteResponse> notes = noteRepo.findByProblemIdOrderByCreatedAtDesc(p.getId())
            .stream().map(this::toNoteResponse).collect(Collectors.toList());
        r.setNotes(notes);

        return r;
    }

    private ProblemNoteResponse toNoteResponse(ProblemNote n) {
        ProblemNoteResponse r = new ProblemNoteResponse();
        r.setId(n.getId());
        r.setProblemId(n.getProblem().getId());
        r.setProblemNumber(n.getProblem().getProblemNumber());
        r.setNoteText(n.getNoteText());
        r.setCreatedBySpId(n.getCreatedBySpId());
        r.setCreatedBySpName(resolveName(n.getCreatedBySpId()));
        r.setUpdatedBySpId(n.getUpdatedBySpId());
        r.setUpdatedBySpName(resolveName(n.getUpdatedBySpId()));
        r.setEdited(n.getEdited());
        r.setCreatedAt(n.getCreatedAt());
        r.setUpdatedAt(n.getUpdatedAt());
        return r;
    }
 
    private KnownErrorRecordResponse toKerResponse(KnownErrorRecord ker) {
        KnownErrorRecordResponse r = new KnownErrorRecordResponse();
        r.setId(ker.getId());
        r.setKerNumber(ker.getKerNumber());
        r.setProblemId(ker.getProblem().getId());
        r.setProblemNumber(ker.getProblem().getProblemNumber());
        r.setTitle(ker.getTitle());
        r.setSymptoms(ker.getSymptoms());
        r.setRootCause(ker.getRootCause());
        r.setWorkaround(ker.getWorkaround());
        r.setPermanentFix(ker.getPermanentFix());
        r.setAffectedCi(ker.getAffectedCi());
        r.setCreatedBySpId(ker.getCreatedBySpId());
        r.setCreatedBySpName(resolveName(ker.getCreatedBySpId()));
        r.setIsActive(ker.getIsActive());
        r.setCreatedAt(ker.getCreatedAt());
        r.setUpdatedAt(ker.getUpdatedAt());
        return r;
    }
 
    /**
     * Use case #31 — spawns the short-lived "problemIncidentLinkProcess" sub-process for a
     * single ProblemIncidentLink event. Fully automatic (a single script task, no wait
     * states), so it runs to completion and is disposed before this call returns.
     */
    private void startIncidentLinkSubProcess(Long problemId, Long incidentId) {
        Map<String, Object> params = new HashMap<>();
        params.put("problemId", problemId);
        params.put("incidentId", incidentId);
        // Unique correlation key per invocation — this sub-process always completes
        // synchronously, so nothing ever needs to look it back up afterwards.
        String correlationKey = "PROBLEM-" + problemId + "-INCIDENT-LINK-" + incidentId + "-" + System.nanoTime();
        workflowEngineService.startProcess(WorkflowEngineService.PROBLEM_INCIDENT_LINK_PROCESS_ID, correlationKey, params);
    }

    // ── Problem Lifecycle ─────────────────────────────────────────
 
    @Override
    @Transactional
    public ProblemResponse createProblem(CreateProblemRequest request) {
        ProblemCategory category = categoryRepo.findById(request.getCategoryId())
            .orElseThrow(() -> new ProblemNotFoundException(
                "Category not found: " + request.getCategoryId()));
     
        // FIX (Bug): manager ID resolution was previously commented out, so every
        // new Problem was saved with managerId=null — breaking getProblemsByManager,
        // manager name display, and manager-targeted notifications. resolveManagerId()
        // already degrades gracefully (logs + returns null) if the user-service call
        // fails, so we no longer need to hard-fail problem creation on lookup failure.
        Long managerId = resolveManagerId(request.getCreatedBySpId());
     
        Problem p = new Problem();
        p.setProblemNumber("PRB-TEMP-" + System.nanoTime());
        p.setTitle(request.getTitle());
        p.setDescription(request.getDescription());
        p.setPriority(request.getPriority());
        p.setImpact(request.getImpact());
        p.setCategory(category);
        p.setCiName(request.getCiName());
        p.setCreatedBySpId(request.getCreatedBySpId());
        p.setManagerId(managerId);
        p.setStatus(ProblemStatus.LOGGED);
     
        if (request.getSubCategoryId() != null) {
            subCategoryRepo.findById(request.getSubCategoryId())
                .ifPresent(p::setSubCategory);
        }
     
        p = problemRepo.save(p);
        p.setProblemNumber(String.format("PRB-%06d", p.getId()));
        p = problemRepo.save(p);

        // Use case #31 — start the jBPM "problemResolutionProcess"; it parks immediately
        // at the "SubmitRca" wait node (the first human-task ITIL stage).
        Map<String, Object> params = new HashMap<>();
        params.put("problemId", p.getId());
        long processInstanceId = workflowEngineService.startProcess(
            WorkflowEngineService.PROBLEM_RESOLUTION_PROCESS_ID, correlationKey(p.getId()), params);
        p.setProcessInstanceId(processInstanceId);
        p = problemRepo.save(p);
     
        // auto-link triggering incident
        if (request.getTriggeringIncidentId() != null) {
            String title = resolveIncidentTitle(request.getTriggeringIncidentId());
            ProblemIncidentLink link = new ProblemIncidentLink();
            link.setProblem(p);
            link.setIncidentId(request.getTriggeringIncidentId());
            link.setIncidentTitle(title);
            link.setLinkedBySpId(request.getCreatedBySpId());
            link.setNotes("Auto-linked as triggering incident during problem creation");
            linkRepo.save(link);
            startIncidentLinkSubProcess(p.getId(), request.getTriggeringIncidentId());
        }
     
        log.info("Problem {} created with managerId={} auto-resolved from user service",
            p.getProblemNumber(), managerId);
        notifService.notifyManagerProblemCreated(p);
        return toResponse(p);
    }
     
    @Override
    @Transactional
    public ProblemResponse linkIncident(Long problemId, LinkIncidentRequest request) {
        Problem p = problemRepo.findById(problemId)
            .orElseThrow(() -> new ProblemNotFoundException("Problem not found: " + problemId));
 
        if (linkRepo.existsByProblemIdAndIncidentId(problemId, request.getIncidentId()))
            throw new IllegalStateException("Incident " + request.getIncidentId()
                + " is already linked to this problem.");
 
        String title = resolveIncidentTitle(request.getIncidentId());
        ProblemIncidentLink link = new ProblemIncidentLink();
        link.setProblem(p);
        link.setIncidentId(request.getIncidentId());
        link.setIncidentTitle(title);
        link.setLinkedBySpId(request.getLinkedBySpId());
        link.setNotes(request.getNotes());
        linkRepo.save(link);
        startIncidentLinkSubProcess(p.getId(), request.getIncidentId());
 
        if (p.getStatus() == ProblemStatus.LOGGED) {
            p.setStatus(ProblemStatus.UNDER_INVESTIGATION);
            p = problemRepo.save(p);
        }
 
        try {
            incidentClient.updateIncidentStatus(request.getIncidentId(), "IN_PROGRESS");
            log.info("Incident {} moved to IN_PROGRESS after problem link", request.getIncidentId());
        } catch (Exception e) {
            log.warn("Could not update incident {} status: {}", request.getIncidentId(), e.getMessage());
        }
 
        log.info("Incident {} linked to problem {}", request.getIncidentId(), p.getProblemNumber());
        return toResponse(p);
    }

    // ── Link Multiple Incidents ─────────────────────────────────────
    @Override
    @Transactional
    public ProblemResponse linkIncidents(Long problemId, LinkIncidentsRequest request) {
        Problem p = problemRepo.findById(problemId)
            .orElseThrow(() -> new ProblemNotFoundException("Problem not found: " + problemId));

        // De-duplicate the incoming list itself, then drop anything already linked,
        // so re-submitting a selection never creates duplicate link rows.
        List<Long> incidentIds = request.getIncidentIds().stream()
            .filter(java.util.Objects::nonNull)
            .distinct()
            .filter(incidentId -> !linkRepo.existsByProblemIdAndIncidentId(problemId, incidentId))
            .collect(Collectors.toList());

        for (Long incidentId : incidentIds) {
            String title = resolveIncidentTitle(incidentId);
            ProblemIncidentLink link = new ProblemIncidentLink();
            link.setProblem(p);
            link.setIncidentId(incidentId);
            link.setIncidentTitle(title);
            link.setLinkedBySpId(request.getLinkedBySpId());
            link.setNotes(request.getNotes());
            linkRepo.save(link);
            startIncidentLinkSubProcess(p.getId(), incidentId);

            try {
                incidentClient.updateIncidentStatus(incidentId, "IN_PROGRESS");
            } catch (Exception e) {
                log.warn("Could not update incident {} status: {}", incidentId, e.getMessage());
            }
        }

        if (!incidentIds.isEmpty() && p.getStatus() == ProblemStatus.LOGGED) {
            p.setStatus(ProblemStatus.UNDER_INVESTIGATION);
            p = problemRepo.save(p);
        }

        log.info("{} incident(s) linked to problem {} (requested {}, skipped {} duplicate(s))",
            incidentIds.size(), p.getProblemNumber(), request.getIncidentIds().size(),
            request.getIncidentIds().size() - incidentIds.size());
        return toResponse(p);
    }

    // ── Unlink Incident ──────────────────────────────────────────────
    @Override
    @Transactional
    public ProblemResponse unlinkIncident(Long problemId, Long linkId) {
        Problem p = problemRepo.findById(problemId)
            .orElseThrow(() -> new ProblemNotFoundException("Problem not found: " + problemId));

        ProblemIncidentLink link = linkRepo.findByIdAndProblemId(linkId, problemId)
            .orElseThrow(() -> new IncidentLinkNotFoundException(
                "Incident link " + linkId + " not found for problem " + problemId));

        // Only the relationship row is removed — the incident record itself,
        // owned by incident-service, is never touched.
        linkRepo.delete(link);

        log.info("Incident {} unlinked from problem {}", link.getIncidentId(), p.getProblemNumber());
        return toResponse(p);
    }
 
    @Override
    @Transactional
    public ProblemResponse submitRca(Long problemId, RcaRequest request) {
        Problem p = problemRepo.findById(problemId)
            .orElseThrow(() -> new ProblemNotFoundException("Problem not found: " + problemId));
 
        if (p.getStatus() == ProblemStatus.RESOLVED || p.getStatus() == ProblemStatus.CLOSED)
            throw new IllegalStateException("Cannot update a resolved/closed problem.");

        // Use case #31 — signal the "SubmitRca" wait node, advancing the jBPM
        // problemResolutionProcess to its "ProvideWorkaround" wait node.
        workflowEngineService.signal(correlationKey(p.getId()), "SubmitRca", Map.of(),
            Map.of("problemId", p.getId()));

        p.setRootCause(request.getRootCause());
        p.setStatus(ProblemStatus.RCA_IN_PROGRESS);
        p = problemRepo.save(p);
        log.info("RCA submitted for problem {}", p.getProblemNumber());
        return toResponse(p);
    }
 
    @Override
    @Transactional
    public ProblemResponse provideWorkaround(Long problemId, WorkaroundRequest request) {
        Problem p = problemRepo.findById(problemId)
            .orElseThrow(() -> new ProblemNotFoundException("Problem not found: " + problemId));
 
        if (p.getStatus() == ProblemStatus.RESOLVED || p.getStatus() == ProblemStatus.CLOSED)
            throw new IllegalStateException("Cannot update a resolved/closed problem.");

        // Use case #31 — signal "ProvideWorkaround", advancing to "ApplyPermanentFix".
        workflowEngineService.signal(correlationKey(p.getId()), "ProvideWorkaround", Map.of(),
            Map.of("problemId", p.getId()));

        p.setWorkaround(request.getWorkaround());
        p.setWorkaroundProvidedAt(LocalDateTime.now());
        p.setStatus(ProblemStatus.WORKAROUND_PROVIDED);
        p = problemRepo.save(p);
        log.info("Workaround provided for problem {}", p.getProblemNumber());
        notifService.notifyManagerWorkaroundProvided(p);
        return toResponse(p);
    }
    @Override
    @Transactional
    public ProblemResponse applyPermanentFix(Long problemId, PermanentFixRequest request) {
        Problem p = problemRepo.findById(problemId)
            .orElseThrow(() -> new ProblemNotFoundException("Problem not found: " + problemId));
 
        if (p.getStatus() == ProblemStatus.RESOLVED || p.getStatus() == ProblemStatus.CLOSED)
            throw new IllegalStateException("Problem is already resolved/closed.");

        // Use case #31 — signal "ApplyPermanentFix" (this stage both applies the fix and
        // records the Known Error, matching the use case's "Known Error Recorded ->
        // Permanent Fix" pairing), advancing to "CloseProblem".
        workflowEngineService.signal(correlationKey(p.getId()), "ApplyPermanentFix", Map.of(),
            Map.of("problemId", p.getId()));

        p.setPermanentFix(request.getPermanentFix());
        p.setPermanentFixAppliedAt(LocalDateTime.now());
        p.setStatus(ProblemStatus.PERMANENT_FIX_IN_PROGRESS);
        p.setHasKnownErrorRecord(true);
        p = problemRepo.save(p);
 
        KnownErrorRecord ker = kerRepo.findByProblemId(problemId).orElse(new KnownErrorRecord());
        boolean isNew = ker.getId() == null;
        ker.setProblem(p);
        ker.setTitle(p.getTitle());
        ker.setSymptoms(request.getSymptoms() != null ? request.getSymptoms() : p.getDescription());
        ker.setRootCause(p.getRootCause());
        ker.setWorkaround(p.getWorkaround());
        ker.setPermanentFix(request.getPermanentFix());
        ker.setAffectedCi(p.getCiName());
        ker.setCreatedBySpId(request.getSpId());
        ker.setIsActive(true);
        ker = kerRepo.save(ker);
 
        if (isNew) {
            ker.setKerNumber(String.format("KER-%06d", ker.getId()));
            ker = kerRepo.save(ker);
        }
 
        p.setStatus(ProblemStatus.KNOWN_ERROR);
        problemRepo.save(p);
 
        List<ProblemIncidentLink> links = linkRepo.findAllByProblemId(problemId);
        for (ProblemIncidentLink l : links) {
            try {
                incidentClient.updateIncidentStatus(l.getIncidentId(), "RESOLVED");
                log.info("Incident {} moved to RESOLVED after permanent fix", l.getIncidentId());
            } catch (Exception e) {
                log.warn("Could not resolve incident {}: {}", l.getIncidentId(), e.getMessage());
            }
        }
 
        log.info("Permanent fix + KEDB {} created for problem {}", ker.getKerNumber(), p.getProblemNumber());
        notifService.notifyManagerPermanentFixFound(p, ker);
        return toResponse(p);
    }
    @Override
    @Transactional
    public ProblemResponse closeProblem(Long problemId, Long closedBySpId) {
        Problem p = problemRepo.findById(problemId)
            .orElseThrow(() -> new ProblemNotFoundException("Problem not found: " + problemId));
 
        if (p.getStatus() == ProblemStatus.CLOSED)
            throw new IllegalStateException("Problem is already closed.");

        // A problem may only be closed once its solution has been documented — either as
        // text (Root Cause + Workaround + Permanent Fix all saved at some point) or as at
        // least one supporting attachment (in any section). Either is sufficient on its own;
        // this is an overall check, not per-field.
        boolean hasAllSolutionText = p.getRootCause() != null && !p.getRootCause().isBlank()
                && p.getWorkaround() != null && !p.getWorkaround().isBlank()
                && p.getPermanentFix() != null && !p.getPermanentFix().isBlank();
        boolean hasAnyAttachment = attachmentRepo.existsByProblemId(p.getId());
        if (!hasAllSolutionText && !hasAnyAttachment) {
            throw new IllegalStateException(
                "Cannot close problem: provide Root Cause, Workaround, and Permanent Fix text, "
                    + "or attach at least one supporting file, before closing.");
        }

        // Use case #31 — signal "CloseProblem", completing the jBPM problemResolutionProcess.
        workflowEngineService.signal(correlationKey(p.getId()), "CloseProblem", Map.of(),
            Map.of("problemId", p.getId()));

        p.setStatus(ProblemStatus.CLOSED);
        p.setClosedAt(LocalDateTime.now());
        p = problemRepo.save(p);
        log.info("Problem {} closed", p.getProblemNumber());
        notifService.notifyManagerProblemClosed(p);
        return toResponse(p);
    }

    // ── US75: Lifecycle Management — Reopen a closed problem ───────
    @Override
    @Transactional
    public ProblemResponse reopenProblem(Long problemId, ReopenProblemRequest request) {
        Problem p = problemRepo.findById(problemId)
            .orElseThrow(() -> new ProblemNotFoundException("Problem not found: " + problemId));

        if (p.getStatus() != ProblemStatus.CLOSED)
            throw new IllegalStateException(
                "Only a closed problem can be reopened. Current status: " + p.getStatus());

        p.setStatus(ProblemStatus.REOPENED);
        p.setReopenedAt(LocalDateTime.now());
        p.setReopenCount(p.getReopenCount() == null ? 1 : p.getReopenCount() + 1);
        // clear the previous closure so the problem reads as actively being reassessed
        p.setClosedAt(null);
        p = problemRepo.save(p);

        // Use case #31 — the previous jBPM process instance already ran to completion when
        // the problem was closed, so reopening starts a brand-new instance, parked again at
        // "SubmitRca" (a reopened problem needs to be re-investigated from RCA onward).
        Map<String, Object> params = new HashMap<>();
        params.put("problemId", p.getId());
        long processInstanceId = workflowEngineService.startProcess(
            WorkflowEngineService.PROBLEM_RESOLUTION_PROCESS_ID, correlationKey(p.getId()), params);
        p.setProcessInstanceId(processInstanceId);
        p = problemRepo.save(p);

        // Auto-log an internal note capturing why the problem was reassessed
        ProblemNote note = new ProblemNote();
        note.setProblem(p);
        note.setNoteText("Problem reopened: " + request.getReason());
        note.setCreatedBySpId(request.getReopenedBySpId());
        noteRepo.save(note);

        log.info("Problem {} reopened by spId={} (reopenCount={})",
            p.getProblemNumber(), request.getReopenedBySpId(), p.getReopenCount());
        notifService.notifyManagerProblemReopened(p, request.getReason());
        return toResponse(p);
    }
    @Override
    public ProblemResponse getProblemById(Long id) {
        return toResponse(problemRepo.findById(id)
            .orElseThrow(() -> new ProblemNotFoundException("Problem not found: " + id)));
    }
 
    @Override
    public ProblemResponse getProblemByNumber(String problemNumber) {
        return toResponse(problemRepo.findByProblemNumber(problemNumber)
            .orElseThrow(() -> new ProblemNotFoundException("Problem not found: " + problemNumber)));
    }
 
    @Override
    public List<ProblemResponse> getAllProblems() {
        return problemRepo.findAllByOrderByCreatedAtDesc()
            .stream().map(this::toResponse).collect(Collectors.toList());
    }
 
    @Override
    public List<ProblemResponse> getProblemsByStatus(ProblemStatus status) {
        return problemRepo.findAllByStatus(status)
            .stream().map(this::toResponse).collect(Collectors.toList());
    }
 
    @Override
    public List<ProblemResponse> getProblemsByPriority(ProblemPriority priority) {
        return problemRepo.findAllByPriority(priority)
            .stream().map(this::toResponse).collect(Collectors.toList());
    }
 
    @Override
    public List<ProblemResponse> getProblemsBySp(Long spId) {
        return problemRepo.findAllByCreatedBySpId(spId)
            .stream().map(this::toResponse).collect(Collectors.toList());
    }
 
    @Override
    public List<ProblemResponse> getProblemsByManager(Long managerId) {
        return problemRepo.findAllByManagerId(managerId)
            .stream().map(this::toResponse).collect(Collectors.toList());
    }
 
    @Override
    public List<ProblemResponse> searchProblems(String keyword) {
        if (keyword == null || keyword.isBlank()) return getAllProblems();
        return problemRepo.searchByKeyword(keyword.trim())
            .stream().map(this::toResponse).collect(Collectors.toList());
    }
    @Override
    public KnownErrorRecordResponse getKerByProblemId(Long problemId) {
        return toKerResponse(kerRepo.findByProblemId(problemId)
            .orElseThrow(() -> new ProblemNotFoundException("No KEDB record for problem: " + problemId)));
    }
 
    @Override
    public List<KnownErrorRecordResponse> getAllKerRecords() {
        return kerRepo.findAllByOrderByCreatedAtDesc()
            .stream().map(this::toKerResponse).collect(Collectors.toList());
    }
 
    @Override
    public List<KnownErrorRecordResponse> searchKedb(String keyword) {
        if (keyword == null || keyword.isBlank()) return getAllKerRecords();
        return kerRepo.searchKedb(keyword.trim())
            .stream().map(this::toKerResponse).collect(Collectors.toList());
    }

    // ── US68: Notes Management — Add internal note ──────────────────
    @Override
    @Transactional
    public ProblemNoteResponse addNote(Long problemId, AddNoteRequest request) {
        Problem p = problemRepo.findById(problemId)
            .orElseThrow(() -> new ProblemNotFoundException("Problem not found: " + problemId));

        ProblemNote note = new ProblemNote();
        note.setProblem(p);
        note.setNoteText(request.getNoteText());
        note.setCreatedBySpId(request.getCreatedBySpId());
        note = noteRepo.save(note);

        log.info("Internal note {} added to problem {} by spId={}",
            note.getId(), p.getProblemNumber(), request.getCreatedBySpId());
        return toNoteResponse(note);
    }

    // ── US69: Notes Management — Edit internal note ──────────────────
    @Override
    @Transactional
    public ProblemNoteResponse editNote(Long problemId, Long noteId, EditNoteRequest request) {
        // ensure the parent problem exists so a bad problemId fails clearly
        if (!problemRepo.existsById(problemId))
            throw new ProblemNotFoundException("Problem not found: " + problemId);

        ProblemNote note = noteRepo.findByIdAndProblemId(noteId, problemId)
            .orElseThrow(() -> new ProblemNoteNotFoundException(
                "Note " + noteId + " not found for problem " + problemId));

        note.setNoteText(request.getNoteText());
        note.setUpdatedBySpId(request.getUpdatedBySpId());
        note.setEdited(true);
        note = noteRepo.save(note);

        log.info("Internal note {} on problem {} edited by spId={}",
            note.getId(), problemId, request.getUpdatedBySpId());
        return toNoteResponse(note);
    }

    // ── Notes Management — List notes ────────────────────────────────
    @Override
    public List<ProblemNoteResponse> getNotes(Long problemId) {
        if (!problemRepo.existsById(problemId))
            throw new ProblemNotFoundException("Problem not found: " + problemId);

        return noteRepo.findByProblemIdOrderByCreatedAtDesc(problemId)
            .stream().map(this::toNoteResponse).collect(Collectors.toList());
    }

    // ── Trending Problems ────────────────────────────────────────────
    @Override
    public List<TrendingProblemResponse> getTrendingProblems() {
        List<TrendingProblemResponse> trending = new ArrayList<>();

        for (Problem p : problemRepo.findAll()) {
            List<ProblemIncidentLink> links = linkRepo.findAllByProblemId(p.getId());
            if (links.isEmpty()) continue; // not recurring — no incidents linked at all

            TrendingProblemResponse t = new TrendingProblemResponse();
            t.setId(p.getId());
            t.setProblemNumber(p.getProblemNumber());
            t.setTitle(p.getTitle());
            t.setLinkedIncidentCount(links.size());
            t.setPriority(p.getPriority());
            t.setStatus(p.getStatus());
            t.setLastIncidentDate(links.stream()
                .map(ProblemIncidentLink::getLinkedAt)
                .filter(java.util.Objects::nonNull)
                .max(Comparator.naturalOrder())
                .orElse(null));
            trending.add(t);
        }

        // Highest recurring incidents first; ties broken by most recent incident
        trending.sort(Comparator
            .comparingLong(TrendingProblemResponse::getLinkedIncidentCount).reversed()
            .thenComparing(TrendingProblemResponse::getLastIncidentDate,
                Comparator.nullsLast(Comparator.reverseOrder())));

        return trending;
    }
}