package com.rvz.serviceeverz.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public class ReopenProblemRequest {

    @NotNull(message = "reopenedBySpId is required")
    private Long reopenedBySpId;

    @NotBlank(message = "A reason for reopening the problem is required")
    private String reason;

    public Long getReopenedBySpId() {
        return reopenedBySpId;
    }

    public void setReopenedBySpId(Long reopenedBySpId) {
        this.reopenedBySpId = reopenedBySpId;
    }

    public String getReason() {
        return reason;
    }

    public void setReason(String reason) {
        this.reason = reason;
    }
}
