package com.rvz.serviceeverz.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public class AddNoteRequest {

    @NotBlank(message = "Note text is required")
    private String noteText;

    @NotNull(message = "createdBySpId is required")
    private Long createdBySpId;

    public String getNoteText() {
        return noteText;
    }

    public void setNoteText(String noteText) {
        this.noteText = noteText;
    }

    public Long getCreatedBySpId() {
        return createdBySpId;
    }

    public void setCreatedBySpId(Long createdBySpId) {
        this.createdBySpId = createdBySpId;
    }
}
