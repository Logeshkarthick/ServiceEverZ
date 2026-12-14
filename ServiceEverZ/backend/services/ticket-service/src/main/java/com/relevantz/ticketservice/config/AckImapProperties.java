package com.relevantz.ticketservice.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * IMAP settings for polling "Acknowledge" reply emails.
 * Points at the SAME Gmail inbox email-ticket-service already polls —
 * just a separate poll loop looking for a different kind of message
 * (acknowledgment replies instead of new-ticket emails).
 */
@Component
@ConfigurationProperties(prefix = "email.imap")
public class AckImapProperties {
    private String host;
    private int    port;
    private String username;
    private String password;
    private String folder = "INBOX";
    private long   ackPollIntervalMs = 30000;

    public String getHost()             { return host; }
    public void   setHost(String v)     { this.host = v; }
    public int    getPort()             { return port; }
    public void   setPort(int v)        { this.port = v; }
    public String getUsername()         { return username; }
    public void   setUsername(String v) { this.username = v; }
    public String getPassword()         { return password; }
    public void   setPassword(String v) { this.password = v; }
    public String getFolder()           { return folder; }
    public void   setFolder(String v)   { this.folder = v; }
    public long   getAckPollIntervalMs()        { return ackPollIntervalMs; }
    public void   setAckPollIntervalMs(long v)  { this.ackPollIntervalMs = v; }
}
