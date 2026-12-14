
package com.rvz.assignmentservice.service;

import java.util.List;
import java.util.Map;

import com.rvz.assignmentservice.dto.request.AcknowledgeRequest;
import com.rvz.assignmentservice.dto.request.TriggerAssignmentRequest;
import com.rvz.assignmentservice.dto.response.AssignmentResponse;

public interface AssignmentService {
    AssignmentResponse triggerAssignment(TriggerAssignmentRequest request);

    // Use case #7 — handle a flood of tickets: jointly solves technician
    // assignment for many tickets in one TimeFold solve instead of one
    // ticket at a time.
    List<AssignmentResponse> triggerBatchAssignment(List<TriggerAssignmentRequest> requests);

    AssignmentResponse acknowledgeTicket(AcknowledgeRequest request);
    AssignmentResponse checkAndReassignIfTimeout(Long ticketId);
    AssignmentResponse getAssignment(Long ticketId);
    List<AssignmentResponse> getAssignmentsBySupportPerson(Long supportPersonId);

    // Called when admin assigns SUPPORT_PERSONNEL role to a user
    void addSupportPersonnelCapacity(Long userId, String fullName);

    // ── Monitor / ITSM endpoints ─────────────────────────────────────────────
    // Returns all assignment records as maps (for monitor page)
    List<Map<String, Object>> getAllAssignments();

    // Returns assignments filtered by status (ASSIGNED / OPEN / REASSIGNED)
    List<AssignmentResponse> getAssignmentsByStatus(String status);
}
