package com.rvz.serviceeverz.service;

import java.util.List;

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
import com.rvz.serviceeverz.enums.ProblemPriority;
import com.rvz.serviceeverz.enums.ProblemStatus;

public interface ProblemService {
	ProblemResponse createProblem(CreateProblemRequest request);

	ProblemResponse linkIncident(Long problemId, LinkIncidentRequest request);

	// ── Link Multiple Incidents ─────────────────────────────────────
	/** Link several incidents to a problem in one call. Incidents already
	 *  linked are skipped silently (no duplicate links are created). */
	ProblemResponse linkIncidents(Long problemId, LinkIncidentsRequest request);

	// ── Unlink Incident ──────────────────────────────────────────────
	/** Remove a single problem↔incident relationship. Only the link row is
	 *  deleted — the incident record itself is untouched. */
	ProblemResponse unlinkIncident(Long problemId, Long linkId);

	ProblemResponse submitRca(Long problemId, RcaRequest request);

	ProblemResponse provideWorkaround(Long problemId, WorkaroundRequest request);

	ProblemResponse applyPermanentFix(Long problemId, PermanentFixRequest request);

	ProblemResponse closeProblem(Long problemId, Long closedBySpId);

	// ── US75: Lifecycle Management — Reopen a closed problem ───────
	ProblemResponse reopenProblem(Long problemId, ReopenProblemRequest request);

	ProblemResponse getProblemById(Long id);

	ProblemResponse getProblemByNumber(String problemNumber);

	List<ProblemResponse> getAllProblems();

	List<ProblemResponse> getProblemsByStatus(ProblemStatus status);

	List<ProblemResponse> getProblemsByPriority(ProblemPriority priority);

	List<ProblemResponse> getProblemsBySp(Long spId);

	List<ProblemResponse> getProblemsByManager(Long managerId);

	List<ProblemResponse> searchProblems(String keyword);

	KnownErrorRecordResponse getKerByProblemId(Long problemId);

	List<KnownErrorRecordResponse> getAllKerRecords();

	List<KnownErrorRecordResponse> searchKedb(String keyword);

	// ── US68 / US69: Notes Management ───────────────────────────────

	/** US68 — ITSM Manager adds an internal note to a problem */
	ProblemNoteResponse addNote(Long problemId, AddNoteRequest request);

	/** US69 — ITSM Manager edits an existing internal note */
	ProblemNoteResponse editNote(Long problemId, Long noteId, EditNoteRequest request);

	/** List all internal notes for a problem, most recent first */
	List<ProblemNoteResponse> getNotes(Long problemId);

	// ── Trending Problems ────────────────────────────────────────────
	/** Problems with the most linked (recurring) incidents, sorted descending.
	 *  Only problems with at least one linked incident are included. */
	List<TrendingProblemResponse> getTrendingProblems();
}
