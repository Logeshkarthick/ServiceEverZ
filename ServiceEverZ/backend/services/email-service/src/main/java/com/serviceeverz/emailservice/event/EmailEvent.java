package com.serviceeverz.emailservice.event;

import java.time.Instant;
import java.util.UUID;

/**
 * Wire payload for the {@code servieceverz.email.events} Kafka topic.
 * <p>
 * Every service that used to call mail-service synchronously over Feign now
 * publishes one of these instead; email-service consumes them and does the
 * actual sending. {@code eventType} travels as a plain String (not the enum
 * itself) so producer and consumer can evolve independently without needing
 * a shared class on the classpath.
 */
public class EmailEvent {

    private String eventId;
    private String eventType;
    private String to;
    private String subject;
    private String body;
    private boolean htmlBody;
    private Long ticketId;
    private String ticketNumber;
    private String sourceService;
    private String occurredAt;

    public EmailEvent() {
    }

    public EmailEvent(EmailEventType eventType, String to, String subject, String body, boolean htmlBody,
            Long ticketId, String ticketNumber, String sourceService) {
        this.eventId = UUID.randomUUID().toString();
        this.eventType = eventType != null ? eventType.name() : EmailEventType.GENERIC.name();
        this.to = to;
        this.subject = subject;
        this.body = body;
        this.htmlBody = htmlBody;
        this.ticketId = ticketId;
        this.ticketNumber = ticketNumber;
        this.sourceService = sourceService;
        this.occurredAt = Instant.now().toString();
    }

    public String getEventId() {
        return eventId;
    }

    public void setEventId(String eventId) {
        this.eventId = eventId;
    }

    public String getEventType() {
        return eventType;
    }

    public void setEventType(String eventType) {
        this.eventType = eventType;
    }

    public String getTo() {
        return to;
    }

    public void setTo(String to) {
        this.to = to;
    }

    public String getSubject() {
        return subject;
    }

    public void setSubject(String subject) {
        this.subject = subject;
    }

    public String getBody() {
        return body;
    }

    public void setBody(String body) {
        this.body = body;
    }

    public boolean isHtmlBody() {
        return htmlBody;
    }

    public void setHtmlBody(boolean htmlBody) {
        this.htmlBody = htmlBody;
    }

    public Long getTicketId() {
        return ticketId;
    }

    public void setTicketId(Long ticketId) {
        this.ticketId = ticketId;
    }

    public String getTicketNumber() {
        return ticketNumber;
    }

    public void setTicketNumber(String ticketNumber) {
        this.ticketNumber = ticketNumber;
    }

    public String getSourceService() {
        return sourceService;
    }

    public void setSourceService(String sourceService) {
        this.sourceService = sourceService;
    }

    public String getOccurredAt() {
        return occurredAt;
    }

    public void setOccurredAt(String occurredAt) {
        this.occurredAt = occurredAt;
    }

    @Override
    public String toString() {
        return "EmailEvent{" + "eventId='" + eventId + '\'' + ", eventType='" + eventType + '\'' + ", to='" + to
                + '\'' + ", subject='" + subject + '\'' + ", ticketId=" + ticketId + ", ticketNumber='"
                + ticketNumber + '\'' + ", sourceService='" + sourceService + '\'' + '}';
    }
}
