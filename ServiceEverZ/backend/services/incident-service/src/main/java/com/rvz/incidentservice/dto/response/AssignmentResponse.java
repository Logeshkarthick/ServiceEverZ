package com.rvz.incidentservice.dto.response;

/**
 * Mirrors assignment-service's AssignmentResponse — only the fields
 * incident-service reads back (who got assigned) are included.
 */
public class AssignmentResponse {

    private Long assignmentId;
    private Long ticketId;
    private Long supportPersonId;
    private String supportPersonName;
    private String status;

    public AssignmentResponse() {}

    public Long getAssignmentId() { return assignmentId; }
    public void setAssignmentId(Long assignmentId) { this.assignmentId = assignmentId; }

    public Long getTicketId() { return ticketId; }
    public void setTicketId(Long ticketId) { this.ticketId = ticketId; }

    public Long getSupportPersonId() { return supportPersonId; }
    public void setSupportPersonId(Long supportPersonId) { this.supportPersonId = supportPersonId; }

    public String getSupportPersonName() { return supportPersonName; }
    public void setSupportPersonName(String supportPersonName) { this.supportPersonName = supportPersonName; }

    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
}
