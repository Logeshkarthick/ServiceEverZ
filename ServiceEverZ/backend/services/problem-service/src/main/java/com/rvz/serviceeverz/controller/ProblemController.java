package com.rvz.serviceeverz.controller;

import java.util.List;

import org.springframework.core.io.Resource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import com.rvz.serviceeverz.dto.request.AddNoteRequest;
import com.rvz.serviceeverz.dto.request.CreateProblemRequest;
import com.rvz.serviceeverz.dto.request.EditNoteRequest;
import com.rvz.serviceeverz.dto.request.LinkIncidentRequest;
import com.rvz.serviceeverz.dto.request.LinkIncidentsRequest;
import com.rvz.serviceeverz.dto.request.PermanentFixRequest;
import com.rvz.serviceeverz.dto.request.RcaRequest;
import com.rvz.serviceeverz.dto.request.ReopenProblemRequest;
import com.rvz.serviceeverz.dto.request.WorkaroundRequest;
import com.rvz.serviceeverz.dto.response.ApiResponse;
import com.rvz.serviceeverz.dto.response.KnownErrorRecordResponse;
import com.rvz.serviceeverz.dto.response.ProblemAttachmentResponse;
import com.rvz.serviceeverz.dto.response.ProblemNoteResponse;
import com.rvz.serviceeverz.dto.response.ProblemResponse;
import com.rvz.serviceeverz.dto.response.TrendingProblemResponse;
import com.rvz.serviceeverz.enums.AttachmentSection;
import com.rvz.serviceeverz.enums.ProblemPriority;
import com.rvz.serviceeverz.enums.ProblemStatus;
import com.rvz.serviceeverz.service.ProblemAttachmentService;
import com.rvz.serviceeverz.service.ProblemService;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/problems")
//@CrossOrigin
public class ProblemController {

	private final ProblemService           service;
	private final ProblemAttachmentService attachmentService;

	public ProblemController(ProblemService service, ProblemAttachmentService attachmentService) {
		this.service           = service;
		this.attachmentService = attachmentService;
	}

	// ── Core Problem Endpoints ────────────────────────────────────

	@PostMapping
	public ResponseEntity<ApiResponse<ProblemResponse>> create(@Valid @RequestBody CreateProblemRequest request) {
		return ResponseEntity.status(HttpStatus.CREATED)
				.body(new ApiResponse<>(true, "Problem created", service.createProblem(request)));
	}

	@PostMapping("/{id}/link-incident")
	public ResponseEntity<ApiResponse<ProblemResponse>> linkIncident(@PathVariable Long id,
			@Valid @RequestBody LinkIncidentRequest request) {
		return ResponseEntity.ok(new ApiResponse<>(true, "Incident linked", service.linkIncident(id, request)));
	}

	/**
	 * POST /api/problems/{id}/link-incidents
	 *
	 * Link MULTIPLE incidents to a single problem in one call (Feature: Link
	 * Multiple Incidents). Incidents already linked to the problem are
	 * silently skipped — no duplicate links are created.
	 */
	@PostMapping("/{id}/link-incidents")
	public ResponseEntity<ApiResponse<ProblemResponse>> linkIncidents(@PathVariable Long id,
			@Valid @RequestBody LinkIncidentsRequest request) {
		return ResponseEntity.ok(new ApiResponse<>(true, "Incidents linked", service.linkIncidents(id, request)));
	}

	/**
	 * DELETE /api/problems/{id}/incident-links/{linkId}
	 *
	 * Unlink a single incident from a problem (Feature: Unlink Incident).
	 * Only the problem↔incident relationship row is removed; the incident
	 * record itself is left untouched in incident-service.
	 */
	@DeleteMapping("/{id}/incident-links/{linkId}")
	public ResponseEntity<ApiResponse<ProblemResponse>> unlinkIncident(@PathVariable Long id,
			@PathVariable Long linkId) {
		return ResponseEntity.ok(new ApiResponse<>(true, "Incident unlinked", service.unlinkIncident(id, linkId)));
	}

	/**
	 * GET /api/problems/trending
	 *
	 * Trending Problems — problems with the highest number of recurring
	 * (linked) incidents, sorted descending. Powers the Trending Problems
	 * page/widget.
	 */
	@GetMapping("/trending")
	public ResponseEntity<ApiResponse<List<TrendingProblemResponse>>> getTrendingProblems() {
		return ResponseEntity.ok(new ApiResponse<>(true, "Trending problems", service.getTrendingProblems()));
	}

	@PutMapping("/{id}/rca")
	public ResponseEntity<ApiResponse<ProblemResponse>> submitRca(@PathVariable Long id,
			@Valid @RequestBody RcaRequest request) {
		return ResponseEntity.ok(new ApiResponse<>(true, "RCA submitted", service.submitRca(id, request)));
	}

	@PutMapping("/{id}/workaround")
	public ResponseEntity<ApiResponse<ProblemResponse>> provideWorkaround(@PathVariable Long id,
			@Valid @RequestBody WorkaroundRequest request) {
		return ResponseEntity
				.ok(new ApiResponse<>(true, "Workaround provided", service.provideWorkaround(id, request)));
	}

	@PutMapping("/{id}/permanent-fix")
	public ResponseEntity<ApiResponse<ProblemResponse>> applyPermanentFix(@PathVariable Long id,
			@Valid @RequestBody PermanentFixRequest request) {
		return ResponseEntity.ok(new ApiResponse<>(true, "Permanent fix applied + KEDB updated",
				service.applyPermanentFix(id, request)));
	}

	@PutMapping("/{id}/close")
	public ResponseEntity<ApiResponse<ProblemResponse>> closeProblem(@PathVariable Long id,
			@RequestParam Long closedBySpId) {
		return ResponseEntity.ok(new ApiResponse<>(true, "Problem closed", service.closeProblem(id, closedBySpId)));
	}

	/**
	 * PUT /api/problems/{id}/reopen
	 *
	 * US75 — Support Personnel reopens a closed problem so it can be
	 * reassessed when necessary. Only allowed while the problem's
	 * current status is CLOSED.
	 */
	@PutMapping("/{id}/reopen")
	public ResponseEntity<ApiResponse<ProblemResponse>> reopenProblem(@PathVariable Long id,
			@Valid @RequestBody ReopenProblemRequest request) {
		return ResponseEntity.ok(new ApiResponse<>(true, "Problem reopened", service.reopenProblem(id, request)));
	}

	@GetMapping("/{id}")
	public ResponseEntity<ApiResponse<ProblemResponse>> getById(@PathVariable Long id) {
		return ResponseEntity.ok(new ApiResponse<>(true, "Problem fetched", service.getProblemById(id)));
	}

	@GetMapping("/number/{problemNumber}")
	public ResponseEntity<ApiResponse<ProblemResponse>> getByNumber(@PathVariable String problemNumber) {
		return ResponseEntity.ok(new ApiResponse<>(true, "Problem fetched", service.getProblemByNumber(problemNumber)));
	}

	@GetMapping
	public ResponseEntity<ApiResponse<List<ProblemResponse>>> getAll() {
		return ResponseEntity.ok(new ApiResponse<>(true, "All problems", service.getAllProblems()));
	}

	@GetMapping("/status/{status}")
	public ResponseEntity<ApiResponse<List<ProblemResponse>>> byStatus(@PathVariable ProblemStatus status) {
		return ResponseEntity.ok(new ApiResponse<>(true, "Problems by status", service.getProblemsByStatus(status)));
	}

	@GetMapping("/priority/{priority}")
	public ResponseEntity<ApiResponse<List<ProblemResponse>>> byPriority(@PathVariable ProblemPriority priority) {
		return ResponseEntity
				.ok(new ApiResponse<>(true, "Problems by priority", service.getProblemsByPriority(priority)));
	}

	@GetMapping("/sp/{spId}")
	public ResponseEntity<ApiResponse<List<ProblemResponse>>> bySp(@PathVariable Long spId) {
		return ResponseEntity.ok(new ApiResponse<>(true, "SP problems", service.getProblemsBySp(spId)));
	}

	@GetMapping("/manager/{managerId}")
	public ResponseEntity<ApiResponse<List<ProblemResponse>>> byManager(@PathVariable Long managerId) {
		return ResponseEntity.ok(new ApiResponse<>(true, "Manager problems", service.getProblemsByManager(managerId)));
	}

	@GetMapping("/search")
	public ResponseEntity<ApiResponse<List<ProblemResponse>>> search(@RequestParam(required = false) String keyword) {
		return ResponseEntity.ok(new ApiResponse<>(true, "Search results", service.searchProblems(keyword)));
	}

	@GetMapping("/{id}/kedb")
	public ResponseEntity<ApiResponse<KnownErrorRecordResponse>> getKer(@PathVariable Long id) {
		return ResponseEntity.ok(new ApiResponse<>(true, "KEDB record", service.getKerByProblemId(id)));
	}

	@GetMapping("/kedb")
	public ResponseEntity<ApiResponse<List<KnownErrorRecordResponse>>> getAllKer() {
		return ResponseEntity.ok(new ApiResponse<>(true, "All KEDB records", service.getAllKerRecords()));
	}

	@GetMapping("/kedb/search")
	public ResponseEntity<ApiResponse<List<KnownErrorRecordResponse>>> searchKedb(
			@RequestParam(required = false) String keyword) {
		return ResponseEntity.ok(new ApiResponse<>(true, "KEDB search results", service.searchKedb(keyword)));
	}

	@GetMapping("/health")
	public ResponseEntity<ApiResponse<String>> health() {
		return ResponseEntity.ok(new ApiResponse<>(true, "Problem service running", "UP"));
	}

	// ── Notes Management Endpoints (US68 / US69) ──────────────────

	/**
	 * POST /api/problems/{id}/notes
	 *
	 * US68 — ITSM Manager adds an internal note to a problem so the
	 * problem receives an efficient solution.
	 */
	@PostMapping("/{id}/notes")
	public ResponseEntity<ApiResponse<ProblemNoteResponse>> addNote(@PathVariable Long id,
			@Valid @RequestBody AddNoteRequest request) {
		return ResponseEntity.status(HttpStatus.CREATED)
				.body(new ApiResponse<>(true, "Note added", service.addNote(id, request)));
	}

	/**
	 * PUT /api/problems/{id}/notes/{noteId}
	 *
	 * US69 — ITSM Manager edits an internal note so the solution
	 * remains accurate and relevant.
	 */
	@PutMapping("/{id}/notes/{noteId}")
	public ResponseEntity<ApiResponse<ProblemNoteResponse>> editNote(@PathVariable Long id,
			@PathVariable Long noteId, @Valid @RequestBody EditNoteRequest request) {
		return ResponseEntity.ok(new ApiResponse<>(true, "Note updated", service.editNote(id, noteId, request)));
	}

	/**
	 * GET /api/problems/{id}/notes
	 *
	 * List all internal notes logged against a problem, most recent first.
	 */
	@GetMapping("/{id}/notes")
	public ResponseEntity<ApiResponse<List<ProblemNoteResponse>>> getNotes(@PathVariable Long id) {
		return ResponseEntity.ok(new ApiResponse<>(true, "Notes fetched", service.getNotes(id)));
	}

	// ── Attachment Endpoints ──────────────────────────────────────

	/**
	 * POST /api/problems/{id}/attachments
	 *
	 * Upload a file attached to a specific section of a problem.
	 *
	 * Request (multipart/form-data):
	 *   - file          : the file to upload (any format)
	 *   - section       : SOLUTION | ROOT_CAUSE | WORKAROUND | PERMANENT_FIX
	 *   - uploadedBySpId: ID of the SP doing the upload
	 */
	@PostMapping(value = "/{id}/attachments", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
	public ResponseEntity<ApiResponse<ProblemAttachmentResponse>> uploadAttachment(
			@PathVariable Long id,
			@RequestParam("file") MultipartFile file,
			@RequestParam("section") AttachmentSection section,
			@RequestParam("uploadedBySpId") Long uploadedBySpId) {

		ProblemAttachmentResponse response =
				attachmentService.uploadAttachment(id, section, file, uploadedBySpId);
		response.setDownloadUrl(buildDownloadUrl(id, response.getId()));

		return ResponseEntity.status(HttpStatus.CREATED)
				.body(new ApiResponse<>(true, "Attachment uploaded", response));
	}

	/**
	 * GET /api/problems/{id}/attachments
	 *
	 * List all attachments for a problem.
	 * Optional query param: section=ROOT_CAUSE (etc.) to filter.
	 */
	@GetMapping("/{id}/attachments")
	public ResponseEntity<ApiResponse<List<ProblemAttachmentResponse>>> listAttachments(
			@PathVariable Long id,
			@RequestParam(required = false) AttachmentSection section) {

		List<ProblemAttachmentResponse> list = attachmentService.getAttachments(id, section);
		list.forEach(a -> a.setDownloadUrl(buildDownloadUrl(id, a.getId())));

		return ResponseEntity.ok(new ApiResponse<>(true, "Attachments fetched", list));
	}

	/**
	 * GET /api/problems/{id}/attachments/{attachmentId}
	 *
	 * Get metadata for a single attachment.
	 */
	@GetMapping("/{id}/attachments/{attachmentId}")
	public ResponseEntity<ApiResponse<ProblemAttachmentResponse>> getAttachment(
			@PathVariable Long id,
			@PathVariable Long attachmentId) {

		ProblemAttachmentResponse response = attachmentService.getAttachmentById(id, attachmentId);
		response.setDownloadUrl(buildDownloadUrl(id, attachmentId));

		return ResponseEntity.ok(new ApiResponse<>(true, "Attachment fetched", response));
	}

	/**
	 * GET /api/problems/{id}/attachments/{attachmentId}/download
	 *
	 * Stream/download the actual file. The browser receives it with the
	 * original file name and correct content type.
	 */
	@GetMapping("/{id}/attachments/{attachmentId}/download")
	public ResponseEntity<Resource> downloadAttachment(
			@PathVariable Long id,
			@PathVariable Long attachmentId) {

		ProblemAttachmentResponse meta     = attachmentService.getAttachmentById(id, attachmentId);
		Resource                  resource = attachmentService.loadAttachmentAsResource(id, attachmentId);

		return ResponseEntity.ok()
				.contentType(MediaType.parseMediaType(meta.getContentType()))
				.header(HttpHeaders.CONTENT_DISPOSITION,
						"attachment; filename=\"" + meta.getOriginalFileName() + "\"")
				.body(resource);
	}

	/**
	 * DELETE /api/problems/{id}/attachments/{attachmentId}
	 *
	 * Delete an attachment (record + physical file).
	 */
	@DeleteMapping("/{id}/attachments/{attachmentId}")
	public ResponseEntity<ApiResponse<String>> deleteAttachment(
			@PathVariable Long id,
			@PathVariable Long attachmentId) {

		attachmentService.deleteAttachment(id, attachmentId);
		return ResponseEntity.ok(new ApiResponse<>(true, "Attachment deleted", null));
	}

	// ── Helper ────────────────────────────────────────────────────

	private String buildDownloadUrl(Long problemId, Long attachmentId) {
		return ServletUriComponentsBuilder.fromCurrentContextPath()
				.path("/api/problems/{problemId}/attachments/{attachmentId}/download")
				.buildAndExpand(problemId, attachmentId)
				.toUriString();
	}
}
