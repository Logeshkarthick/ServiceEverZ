package com.rvz.incidentservice.dto.request;

/**
 * Mirrors assignment-service's TriggerAssignmentRequest — only the fields
 * incident-service needs to send for an auto-assign (supportPersonId and
 * assignedByName stay null, which is what routes to the auto/TimeFold path
 * on the other end).
 */
public class TriggerAssignmentRequest {

    private Long ticketId;
    private String ticketType;
    private String priority;
    private Double estimatedHours;
    private Double responseTimeHours;
    private Long supportPersonId;
    private String assignedByName;

    public TriggerAssignmentRequest() {}

    public Long getTicketId() { return ticketId; }
    public void setTicketId(Long ticketId) { this.ticketId = ticketId; }

    public String getTicketType() { return ticketType; }
    public void setTicketType(String ticketType) { this.ticketType = ticketType; }

    public String getPriority() { return priority; }
    public void setPriority(String priority) { this.priority = priority; }

    public Double getEstimatedHours() { return estimatedHours; }
    public void setEstimatedHours(Double estimatedHours) { this.estimatedHours = estimatedHours; }

    public Double getResponseTimeHours() { return responseTimeHours; }
    public void setResponseTimeHours(Double responseTimeHours) { this.responseTimeHours = responseTimeHours; }

    public Long getSupportPersonId() { return supportPersonId; }
    public void setSupportPersonId(Long supportPersonId) { this.supportPersonId = supportPersonId; }

    public String getAssignedByName() { return assignedByName; }
    public void setAssignedByName(String assignedByName) { this.assignedByName = assignedByName; }
}
