package com.rvz.serviceeverz.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public class EditNoteRequest {

    @NotBlank(message = "Note text is required")
    private String noteText;

    @NotNull(message = "updatedBySpId is required")
    private Long updatedBySpId;

    public String getNoteText() {
        return noteText;
    }

    public void setNoteText(String noteText) {
        this.noteText = noteText;
    }

    public Long getUpdatedBySpId() {
        return updatedBySpId;
    }

    public void setUpdatedBySpId(Long updatedBySpId) {
        this.updatedBySpId = updatedBySpId;
    }
}
