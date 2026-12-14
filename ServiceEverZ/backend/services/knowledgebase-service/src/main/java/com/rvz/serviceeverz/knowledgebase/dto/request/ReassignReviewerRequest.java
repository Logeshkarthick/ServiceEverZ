package com.rvz.serviceeverz.knowledgebase.dto.request;

import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.NotNull;

public class ReassignReviewerRequest {

	@NotNull(message = "newReviewerId is required and must be a valid user ID")
	@JsonProperty("newReviewerId")
	private Long newReviewerId;

	@JsonProperty("reassignedBy")
	private Long reassignedBy;

	@JsonProperty("reason")
	private String reason;

	public Long getNewReviewerId() {
		return newReviewerId;
	}

	public void setNewReviewerId(Long n) {
		this.newReviewerId = n;
	}

	public Long getReassignedBy() {
		return reassignedBy;
	}

	public void setReassignedBy(Long r) {
		this.reassignedBy = r;
	}

	public String getReason() {
		return reason;
	}

	public void setReason(String reason) {
		this.reason = reason;
	}
}
