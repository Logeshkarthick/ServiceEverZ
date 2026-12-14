package com.rvz.incidentservice.service.impl;

import java.io.IOException;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;
import java.util.stream.Collectors;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import com.rvz.incidentservice.client.AssignmentClient;
import com.rvz.incidentservice.client.ServiceCatalogClient;
import com.rvz.incidentservice.dto.ApiResponse;
import com.rvz.incidentservice.dto.request.CreateIncidentRequest;
import com.rvz.incidentservice.dto.request.TriggerAssignmentRequest;
import com.rvz.incidentservice.dto.request.UpdateIncidentRequest;
import com.rvz.incidentservice.dto.response.AssignmentResponse;
import com.rvz.incidentservice.dto.response.IncidentResponse;
import com.rvz.incidentservice.entity.Incident;
import com.rvz.incidentservice.entity.IncidentAttachment;
import com.rvz.incidentservice.exception.IncidentException;
import com.rvz.incidentservice.exception.ResourceNotFoundException;
import com.rvz.incidentservice.repository.IncidentAttachmentRepository;
import com.rvz.incidentservice.repository.IncidentRepository;
import com.rvz.incidentservice.service.IncidentService;

@Service
public class IncidentServiceImpl implements IncidentService {

    private static final Logger log = LoggerFactory.getLogger(IncidentServiceImpl.class);

    private final IncidentRepository incidentRepository;
    private final ServiceCatalogClient serviceCatalogClient;
    private final AssignmentClient   assignmentClient;
    private final IncidentAttachmentRepository attachmentRepository;
    public IncidentServiceImpl(IncidentRepository incidentRepository,
                               ServiceCatalogClient serviceCatalogClient,
                               AssignmentClient assignmentClient,
                               IncidentAttachmentRepository attachmentRepository) {
        this.incidentRepository = incidentRepository;
        this.serviceCatalogClient = serviceCatalogClient;
        this.assignmentClient   = assignmentClient;
        this.attachmentRepository =attachmentRepository;
    }

    // ─────────────────────────────────────────────────────────────────────────
    //  CREATE
    // ─────────────────────────────────────────────────────────────────────────

    @Override
    public IncidentResponse createIncident(CreateIncidentRequest request) {

        Incident incident = new Incident();

        // Identifiers
        incident.setTicketNumber(generateIncidentNumber());
        incident.setTicketType("Incident");

        // Requester
        incident.setUserId(request.getUserId());
        incident.setRequesterName(request.getRequesterName());
        incident.setEmail(request.getEmail());

        // Classification
        incident.setCategoryId(request.getCategoryId());
        incident.setSubCategoryId(request.getSubCategoryId());

        // Core
        incident.setSubject(request.getSubject());
        incident.setDescription(request.getDescription());
        incident.setStatus("New");                   // always New on creation
        incident.setPriority(request.getPriority());

        // Incident-specific
        incident.setBreachByUser(request.getBreachByUser());
        incident.setOccurredAt(request.getOccurredAt());
        incident.setSource(request.getSource());
        incident.setIncidentLocation(request.getIncidentLocation());
        incident.setOfficeLocation(request.getOfficeLocation());
        incident.setAttachmentPath(request.getAttachmentPath());

        // Audit
        incident.setCreatedAt(LocalDateTime.now());
        incident.setUpdatedAt(LocalDateTime.now());

        // Incidents are NOT auto-assigned on creation. They are saved with
        // assignedTo = null so they appear in the ITSM manager's unassigned
        // queue (ManualAssignPage / GET /api/incidents/all), and are assigned
        // to a specific support person from there (see assignIncident()).
        Incident saved = incidentRepository.save(incident);

        // Enrich transient fields
        try {
            enrichWithMasterData(saved,
                    request.getCategoryName(),
                    request.getSubCategoryName());
        } catch (Exception ignored) {}

        return toResponse(saved);
    }

    // ─────────────────────────────────────────────────────────────────────────
    //  READ
    // ─────────────────────────────────────────────────────────────────────────

    @Override
    public IncidentResponse getIncident(Long incidentId) {
        Incident incident = incidentRepository.findById(incidentId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Incident not found: " + incidentId));
        try { enrichWithMasterData(incident, null, null); } catch (Exception ignored) {}
        return toResponse(incident);
    }

    @Override
    public List<IncidentResponse> getIncidentsByUser(Long userId) {
        return incidentRepository.findByUserIdOrderByCreatedAtDesc(userId)
                .stream()
                .map(i -> {
                    try { enrichWithMasterData(i, null, null); } catch (Exception ignored) {}
                    return toResponse(i);
                })
                .collect(Collectors.toList());
    }

    @Override
    public List<IncidentResponse> getIncidentsByAssignee(Long assignedTo) {
        return incidentRepository.findByAssignedToOrderByCreatedAtDesc(assignedTo)
                .stream()
                .map(i -> {
                    try { enrichWithMasterData(i, null, null); } catch (Exception ignored) {}
                    return toResponse(i);
                })
                .collect(Collectors.toList());
    }

    // ─────────────────────────────────────────────────────────────────────────
    //  PRIVATE HELPERS
    // ─────────────────────────────────────────────────────────────────────────

    /**
     * Auto-assign incident via assignment-service's TimeFold-backed /trigger
     * endpoint — same solver that balances workload and weighs SLA urgency
     * for tickets, now doing it for incidents too, against the same
     * technician pool. No master-data-service call here: assignment-service
     * keeps its own active-support-personnel table (SupportPersonnelCapacity)
     * and doesn't depend on master-data-service either.
     *
     * ticketType="INCIDENT" keeps incident assignments in their own bucket
     * inside assignment-service (it looks up/saves by ticketId+ticketType,
     * so an incident id colliding with a ticket id is never a problem).
     *
     * Non-fatal by design, same as before: any failure (assignment-service
     * down, no eligible technicians, etc.) leaves assignedTo = null and the
     * incident still saves — caller already wraps this in try/catch.
     */
    private void assignToSupportPersonnel(Incident incident) {
        TriggerAssignmentRequest request = new TriggerAssignmentRequest();
        request.setTicketId(incident.getIncidentId());
        request.setTicketType("INCIDENT");
        request.setPriority(incident.getPriority());
        // supportPersonId and assignedByName stay null — this is the auto/TimeFold path.

        ApiResponse<AssignmentResponse> response = assignmentClient.triggerAssignment(request);
        if (response == null || !response.isSuccess() || response.getData() == null) {
            return;
        }

        AssignmentResponse data = response.getData();
        incident.setAssignedTo(data.getSupportPersonId());
        incident.setAssignedToName(data.getSupportPersonName());
    }

    // Name caches, filled from the service-catalog list endpoints (the same
    // endpoints the frontend catalog browser uses) and refreshed periodically
    // so renames still show up.
    private static final long NAME_CACHE_TTL_MS = 5 * 60 * 1000L;
    private final Map<Long, String> categoryNameCache    = new ConcurrentHashMap<>();
    private final Map<Long, String> subCategoryNameCache = new ConcurrentHashMap<>();
    private volatile long nameCacheStamp = 0L;

    private void expireNameCacheIfStale() {
        long now = System.currentTimeMillis();
        if (now - nameCacheStamp > NAME_CACHE_TTL_MS) {
            categoryNameCache.clear();
            subCategoryNameCache.clear();
            nameCacheStamp = now;
        }
    }

    /** Enrich transient category/subcategory names from service-catalog */
    private void enrichWithMasterData(Incident incident,
                                      String catNameHint,
                                      String subCatNameHint) {
        if (catNameHint != null && !catNameHint.isBlank()) {
            incident.setCategoryName(catNameHint);
        }
        if (subCatNameHint != null && !subCatNameHint.isBlank()) {
            incident.setSubCategoryName(subCatNameHint);
        }

        if (isBlank(incident.getCategoryName()) && incident.getCategoryId() != null) {
            try {
                incident.setCategoryName(resolveCategoryName(incident.getCategoryId().longValue()));
            } catch (Exception e) {
                log.warn("Category lookup failed for id={}: {}", incident.getCategoryId(), e.getMessage());
            }
            if (isBlank(incident.getCategoryName())) {
                log.warn("No service-catalog category found for id={}", incident.getCategoryId());
            }
        }
        if (isBlank(incident.getSubCategoryName())
                && incident.getSubCategoryId() != null && incident.getCategoryId() != null) {
            try {
                incident.setSubCategoryName(resolveSubCategoryName(
                        incident.getCategoryId().longValue(),
                        incident.getSubCategoryId().longValue()));
            } catch (Exception e) {
                log.warn("Subcategory lookup failed for id={}: {}", incident.getSubCategoryId(), e.getMessage());
            }
            if (isBlank(incident.getSubCategoryName())) {
                log.warn("No service-catalog subcategory found for id={} (categoryId={})",
                        incident.getSubCategoryId(), incident.getCategoryId());
            }
        }
    }

    private String resolveCategoryName(Long id) {
        expireNameCacheIfStale();
        String cached = categoryNameCache.get(id);
        if (cached != null) return cached;
        for (Map<String, Object> m : asMapList(serviceCatalogClient.getCategories(false))) {
            Long mid = idOf(m.get("id"));
            String n = nameOf(m);
            if (mid != null && n != null) categoryNameCache.put(mid, n);
        }
        return categoryNameCache.get(id);
    }

    private String resolveSubCategoryName(Long categoryId, Long subId) {
        expireNameCacheIfStale();
        String cached = subCategoryNameCache.get(subId);
        if (cached != null) return cached;
        for (Map<String, Object> m : asMapList(
                serviceCatalogClient.getSubcategories(categoryId, false))) {
            Long mid = idOf(m.get("id"));
            String n = nameOf(m);
            if (mid != null && n != null) subCategoryNameCache.put(mid, n);
        }
        return subCategoryNameCache.get(subId);
    }

    private static boolean isBlank(String s) {
        return s == null || s.isBlank();
    }

    private static Long idOf(Object v) {
        if (v instanceof Number n) return n.longValue();
        if (v instanceof String s) {
            try { return Long.valueOf(s.trim()); } catch (NumberFormatException ignored) { }
        }
        return null;
    }

    private static String nameOf(Map<String, Object> m) {
        Object v = m.get("name");
        return (v instanceof String s && !s.isBlank()) ? s : null;
    }

    /** Accepts a plain JSON array, or an object wrapping one in data/content. */
    @SuppressWarnings("unchecked")
    private static List<Map<String, Object>> asMapList(Object raw) {
        if (raw instanceof Map<?, ?> wrapper) {
            Object inner = wrapper.get("data") != null ? wrapper.get("data") : wrapper.get("content");
            raw = inner;
        }
        if (raw instanceof List<?> list) {
            return list.stream()
                    .filter(e -> e instanceof Map)
                    .map(e -> (Map<String, Object>) e)
                    .collect(Collectors.toList());
        }
        return List.of();
    }

    private String generateIncidentNumber() {
        return "INC-" + System.currentTimeMillis()
                + ThreadLocalRandom.current().nextInt(100, 999);
    }

    private Long toLong(Object val) {
        if (val == null) return null;
        if (val instanceof Number) return ((Number) val).longValue();
        try { return Long.parseLong(val.toString()); }
        catch (Exception e) { return null; }
    }

    private IncidentResponse toResponse(Incident i) {
        IncidentResponse r = new IncidentResponse();
        r.setIncidentId(i.getIncidentId());
        r.setTicketNumber(i.getTicketNumber());
        r.setTicketType(i.getTicketType());
        r.setUserId(i.getUserId());
        r.setRequesterName(i.getRequesterName());
        r.setEmail(i.getEmail());
        r.setCategoryId(i.getCategoryId());
        r.setSubCategoryId(i.getSubCategoryId());
        r.setCategoryName(i.getCategoryName());
        r.setSubCategoryName(i.getSubCategoryName());
        r.setSubject(i.getSubject());
        r.setDescription(i.getDescription());
        r.setStatus(i.getStatus());
        r.setPriority(i.getPriority());
        r.setBreachByUser(i.getBreachByUser());
        r.setOccurredAt(i.getOccurredAt());
        r.setSource(i.getSource());
        r.setIncidentLocation(i.getIncidentLocation());
        r.setOfficeLocation(i.getOfficeLocation());
        r.setAttachmentPath(i.getAttachmentPath());
        // r.setAssignedTo(i.getAssignedTo());
        // r.setAssignedToName(i.getAssignedToName());
        // r.setCreatedAt(i.getCreatedAt());
        // r.setUpdatedAt(i.getUpdatedAt());
        // return r;

        r.setAssignedTo(i.getAssignedTo());
        r.setAssignedToName(i.getAssignedToName());
        r.setResolutionNotes(i.getResolutionNotes());
        r.setCreatedAt(i.getCreatedAt());
        r.setUpdatedAt(i.getUpdatedAt());
 
        // Load attachments and base64-encode for frontend
        if (i.getIncidentId() != null) {
            try {
                List<IncidentAttachment> atts =
                        attachmentRepository.findAllByIncidentId(i.getIncidentId());
                List<IncidentResponse.AttachmentDto> dtos = atts.stream()
                        .map(a -> {
                            IncidentResponse.AttachmentDto dto = new IncidentResponse.AttachmentDto();
                            dto.setAttachmentID(a.getId());
                            dto.setFilename(a.getFileName());
                            dto.setMimeType(a.getFileType());
                            if (a.getFileData() != null) {
                                dto.setFile(java.util.Base64.getEncoder()
                                        .encodeToString(a.getFileData()));
                            }
                            return dto;
                        })
                        .collect(Collectors.toList());
                r.setAttachments(dtos);
            } catch (Exception ignored) {}
        }
 
        return r;
 
    }

	@Override
public IncidentResponse updateIncident(Long incidentId, UpdateIncidentRequest request) {
    Incident incident = incidentRepository.findById(incidentId)
            .orElseThrow(() -> new ResourceNotFoundException("Incident not found: " + incidentId));
 
    // if ("Closed".equalsIgnoreCase(incident.getStatus())) {
    //     throw new com.rvz.incidentservice.exception.IncidentException("Cannot update a Closed incident");
    // }
 
    if ("CLOSED".equalsIgnoreCase(incident.getStatus())) {
        throw new com.rvz.incidentservice.exception.IncidentException("Cannot update a Closed incident");
    }
    // When resolving: set status to Pending_User_Ack
    if ("Pending_User_Ack".equalsIgnoreCase(request.getStatus()) ||
        "PENDING_USER_ACK".equalsIgnoreCase(request.getStatus())) {
        request.setStatus("PENDING_USER_ACK");
    }
    // Partial update — only set non-null fields
    if (request.getStatus()           != null) incident.setStatus(request.getStatus());
    if (request.getPriority()         != null) incident.setPriority(request.getPriority());
    if (request.getAssignedTo()       != null) {
        // Auto-promote from New → In Progress when assigning
        if ("New".equalsIgnoreCase(incident.getStatus())) {
            incident.setStatus("IN_PROGRESS");
        }
        incident.setAssignedTo(request.getAssignedTo());
    }
    if (request.getAssignedToName()   != null) incident.setAssignedToName(request.getAssignedToName());
    if (request.getBreachByUser()     != null) incident.setBreachByUser(request.getBreachByUser());
    if (request.getIncidentLocation() != null) incident.setIncidentLocation(request.getIncidentLocation());
    if (request.getOfficeLocation()   != null) incident.setOfficeLocation(request.getOfficeLocation());
    if (request.getAttachmentPath()   != null) incident.setAttachmentPath(request.getAttachmentPath());
     
    if (request.getResolutionNotes()  != null) incident.setResolutionNotes(request.getResolutionNotes());


    incident.setUpdatedAt(LocalDateTime.now());
    Incident saved = incidentRepository.save(incident);
 
    try { enrichWithMasterData(saved, null, null); } catch (Exception ignored) {}
 
    return toResponse(saved);
}
 
@Override
public List<IncidentResponse> getAllIncidents() {
    return incidentRepository.findAll()
            .stream()
            .map(i -> {
                try { enrichWithMasterData(i, null, null); } catch (Exception ignored) {}
                return toResponse(i);
            })
            .collect(Collectors.toList());
}

@Override
public void saveAttachment(Long incidentId, MultipartFile file) {
    try {
        IncidentAttachment attachment = attachmentRepository
                .findByIncidentId(incidentId)
                .orElse(new IncidentAttachment());
 
        attachment.setIncidentId(incidentId);
        attachment.setFileName(file.getOriginalFilename());
        attachment.setFileType(file.getContentType());
        attachment.setFileSize(file.getSize());
        attachment.setFileData(file.getBytes());
 
        attachmentRepository.save(attachment);
 
        // Also store filename reference on incident for quick display
        Incident incident = incidentRepository.findById(incidentId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Incident not found: " + incidentId));
        incident.setAttachmentPath(file.getOriginalFilename());
        incident.setUpdatedAt(LocalDateTime.now());
        incidentRepository.save(incident);
 
    } catch (IOException e) {
        throw new IncidentException("Failed to save attachment: " + e.getMessage());
    }
}
 
@Override
public IncidentAttachment getAttachment(Long incidentId) {
    return attachmentRepository.findByIncidentId(incidentId)
            .orElseThrow(() -> new ResourceNotFoundException(
                    "No attachment found for incident: " + incidentId));
}
 

}
