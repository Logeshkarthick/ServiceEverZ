package com.relevantz.ticketservice.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public class EditCommentRequest {

    @NotBlank(message = "Updated body is required")
    private String body;

    /** ID of the user attempting the edit — must match comment owner */
    @NotNull(message = "RequesterId is required")
    private Long requesterId;

    public String getBody() { return body; }
    public void setBody(String body) { this.body = body; }

    public Long getRequesterId() { return requesterId; }
    public void setRequesterId(Long requesterId) { this.requesterId = requesterId; }
}
