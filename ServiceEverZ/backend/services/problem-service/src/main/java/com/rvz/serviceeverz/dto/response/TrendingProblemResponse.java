package com.rvz.serviceeverz.dto.response;

import java.time.LocalDateTime;

import com.rvz.serviceeverz.enums.ProblemPriority;
import com.rvz.serviceeverz.enums.ProblemStatus;

/**
 * Lightweight projection used by the Trending Problems widget/page.
 *
 * A problem is considered "trending" when it has multiple incidents linked
 * to it (i.e. the same underlying issue is being reported repeatedly).
 * The list is sorted by linkedIncidentCount, descending.
 */
public class TrendingProblemResponse {

	private Long id;
	private String problemNumber;
	private String title;
	private long linkedIncidentCount;
	private ProblemPriority priority;
	private ProblemStatus status;
	private LocalDateTime lastIncidentDate;

	public Long getId() {
		return id;
	}

	public void setId(Long id) {
		this.id = id;
	}

	public String getProblemNumber() {
		return problemNumber;
	}

	public void setProblemNumber(String problemNumber) {
		this.problemNumber = problemNumber;
	}

	public String getTitle() {
		return title;
	}

	public void setTitle(String title) {
		this.title = title;
	}

	public long getLinkedIncidentCount() {
		return linkedIncidentCount;
	}

	public void setLinkedIncidentCount(long linkedIncidentCount) {
		this.linkedIncidentCount = linkedIncidentCount;
	}

	public ProblemPriority getPriority() {
		return priority;
	}

	public void setPriority(ProblemPriority priority) {
		this.priority = priority;
	}

	public ProblemStatus getStatus() {
		return status;
	}

	public void setStatus(ProblemStatus status) {
		this.status = status;
	}

	public LocalDateTime getLastIncidentDate() {
		return lastIncidentDate;
	}

	public void setLastIncidentDate(LocalDateTime lastIncidentDate) {
		this.lastIncidentDate = lastIncidentDate;
	}
}
