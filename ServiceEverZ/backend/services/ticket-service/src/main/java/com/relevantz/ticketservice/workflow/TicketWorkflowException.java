package com.relevantz.ticketservice.workflow;

import com.relevantz.ticketservice.exception.BadRequestException;

/**
 * Raised when a requested ticket status change is not a legal move in the
 * ticket-lifecycle.bpmn2 process graph (no such sequence flow exists), or
 * when it is a legal move but its guard condition fails (e.g. resolving a
 * ticket with no resolution notes).
 *
 * Extends {@link BadRequestException} so it is already handled by the
 * existing {@code GlobalExceptionHandler} and surfaces as a clean HTTP 400
 * with no changes needed there.
 */
public class TicketWorkflowException extends BadRequestException {

    public TicketWorkflowException(String message) {
        super(message);
    }
}
