package com.relevantz.ticketservice.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.LocalDateTime;

/**
 * Tracks Message-IDs of "Acknowledge" reply emails already handled by the
 * IMAP poller, so the same reply is never processed twice — same lesson
 * learned from email-ticket-service (never rely on the Gmail SEEN flag alone).
 */
@Entity
@Table(name = "processed_ack_email")
public class ProcessedAckEmail {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 255)
    private String messageId;

    private LocalDateTime processedAt;

    public ProcessedAckEmail() {}

    public ProcessedAckEmail(String messageId) {
        this.messageId = messageId;
        this.processedAt = LocalDateTime.now();
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getMessageId() { return messageId; }
    public void setMessageId(String messageId) { this.messageId = messageId; }
    public LocalDateTime getProcessedAt() { return processedAt; }
    public void setProcessedAt(LocalDateTime processedAt) { this.processedAt = processedAt; }
}
