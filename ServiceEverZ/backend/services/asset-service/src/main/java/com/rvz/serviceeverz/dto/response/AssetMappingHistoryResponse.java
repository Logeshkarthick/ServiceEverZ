package com.rvz.serviceeverz.dto.response;

import java.time.LocalDateTime;

/**
 * Response DTO for AssetMappingHistory.
 *
 * Unlike the raw AssetMappingHistory entity (which only stores ids), this
 * carries the mapping number and resolved user/SP names so the UI does not
 * have to show bare numeric ids.
 */
public class AssetMappingHistoryResponse {

	private Long id;
	private Long mappingId;
	private String mappingNumber;
	private Long assetId;
	private String assetTag;
	private Long ticketId;
	private Long userId;
	private String userName;
	private Long assignedBySpId;
	private String spName;
	private Long approvedByManagerId;
	private String approvedByManagerName;
	private LocalDateTime assignedFrom;
	private LocalDateTime assignedTo;
	private String action;
	private String spRemarks;
	private String managerRemarks;
	private LocalDateTime recordedAt;

	public Long getId() { return id; }
	public void setId(Long id) { this.id = id; }

	public Long getMappingId() { return mappingId; }
	public void setMappingId(Long mappingId) { this.mappingId = mappingId; }

	public String getMappingNumber() { return mappingNumber; }
	public void setMappingNumber(String mappingNumber) { this.mappingNumber = mappingNumber; }

	public Long getAssetId() { return assetId; }
	public void setAssetId(Long assetId) { this.assetId = assetId; }

	public String getAssetTag() { return assetTag; }
	public void setAssetTag(String assetTag) { this.assetTag = assetTag; }

	public Long getTicketId() { return ticketId; }
	public void setTicketId(Long ticketId) { this.ticketId = ticketId; }

	public Long getUserId() { return userId; }
	public void setUserId(Long userId) { this.userId = userId; }

	public String getUserName() { return userName; }
	public void setUserName(String userName) { this.userName = userName; }

	public Long getAssignedBySpId() { return assignedBySpId; }
	public void setAssignedBySpId(Long assignedBySpId) { this.assignedBySpId = assignedBySpId; }

	public String getSpName() { return spName; }
	public void setSpName(String spName) { this.spName = spName; }

	public Long getApprovedByManagerId() { return approvedByManagerId; }
	public void setApprovedByManagerId(Long approvedByManagerId) { this.approvedByManagerId = approvedByManagerId; }

	public String getApprovedByManagerName() { return approvedByManagerName; }
	public void setApprovedByManagerName(String approvedByManagerName) { this.approvedByManagerName = approvedByManagerName; }

	public LocalDateTime getAssignedFrom() { return assignedFrom; }
	public void setAssignedFrom(LocalDateTime assignedFrom) { this.assignedFrom = assignedFrom; }

	public LocalDateTime getAssignedTo() { return assignedTo; }
	public void setAssignedTo(LocalDateTime assignedTo) { this.assignedTo = assignedTo; }

	public String getAction() { return action; }
	public void setAction(String action) { this.action = action; }

	public String getSpRemarks() { return spRemarks; }
	public void setSpRemarks(String spRemarks) { this.spRemarks = spRemarks; }

	public String getManagerRemarks() { return managerRemarks; }
	public void setManagerRemarks(String managerRemarks) { this.managerRemarks = managerRemarks; }

	public LocalDateTime getRecordedAt() { return recordedAt; }
	public void setRecordedAt(LocalDateTime recordedAt) { this.recordedAt = recordedAt; }
}
