package com.rvz.serviceeverz.entity;

import jakarta.persistence.*;
import java.time.LocalDateTime;

import com.rvz.serviceeverz.enums.FreezeReason;

@Entity
@Table(name = "freeze_windows")
public class FreezeWindow {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    // Legacy free-text reason column. Superseded by reasonCode/reasonDetail below
    // (see db/migration_freeze_window_reason_dropdown.sql) but kept populated for
    // backward compatibility until that column is dropped from the schema.
    @Column(nullable = false, columnDefinition = "TEXT")
    private String reason;

    @Enumerated(EnumType.STRING)
    @Column(name = "reason_code", nullable = false, length = 64)
    private FreezeReason reasonCode;

    @Column(name = "reason_detail", columnDefinition = "TEXT")
    private String reasonDetail;

    @Column(name = "freeze_start", nullable = false)
    private LocalDateTime freezeStart;
    @Column(name = "freeze_end", nullable = false)
    private LocalDateTime freezeEnd;
    @Column(name = "created_by_manager_id", nullable = false)
    private Long createdByManagerId;
    @Column(name = "notification_sent")
    private Boolean notificationSent;
    @Column(name = "created_at", updatable = false)
    private LocalDateTime createdAt;

    @PrePersist
    protected void onCreate() {
        createdAt = LocalDateTime.now();
    }

    public FreezeWindow() {
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getReason() {
        return reason;
    }

    public void setReason(String v) {
        this.reason = v;
    }

    public FreezeReason getReasonCode() {
        return reasonCode;
    }

    public void setReasonCode(FreezeReason v) {
        this.reasonCode = v;
    }

    public String getReasonDetail() {
        return reasonDetail;
    }

    public void setReasonDetail(String v) {
        this.reasonDetail = v;
    }

    public LocalDateTime getFreezeStart() {
        return freezeStart;
    }

    public void setFreezeStart(LocalDateTime v) {
        this.freezeStart = v;
    }

    public LocalDateTime getFreezeEnd() {
        return freezeEnd;
    }

    public void setFreezeEnd(LocalDateTime v) {
        this.freezeEnd = v;
    }

    public Long getCreatedByManagerId() {
        return createdByManagerId;
    }

    public void setCreatedByManagerId(Long v) {
        this.createdByManagerId = v;
    }

    public Boolean getNotificationSent() {
        return notificationSent;
    }

    public void setNotificationSent(Boolean v) {
        this.notificationSent = v;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(LocalDateTime v) {
        this.createdAt = v;
    }
}
