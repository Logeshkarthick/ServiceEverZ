package com.rvz.serviceeverz.dto.request;

import java.util.List;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;

/**
 * Request body for linking MULTIPLE incidents to a single problem in one call.
 *
 * Used by: POST /api/problems/{id}/link-incidents
 *
 * Any incidentId already linked to the problem is silently skipped (not
 * re-linked, not treated as an error) so a Support Personnel can re-submit
 * a selection without worrying about partial duplicates.
 */
public class LinkIncidentsRequest {

	@NotEmpty(message = "At least one incident ID is required")
	private List<Long> incidentIds;

	@NotNull(message = "Support Personnel ID is required")
	private Long linkedBySpId;

	private String notes;

	public List<Long> getIncidentIds() {
		return incidentIds;
	}

	public void setIncidentIds(List<Long> incidentIds) {
		this.incidentIds = incidentIds;
	}

	public Long getLinkedBySpId() {
		return linkedBySpId;
	}

	public void setLinkedBySpId(Long linkedBySpId) {
		this.linkedBySpId = linkedBySpId;
	}

	public String getNotes() {
		return notes;
	}

	public void setNotes(String notes) {
		this.notes = notes;
	}
}
