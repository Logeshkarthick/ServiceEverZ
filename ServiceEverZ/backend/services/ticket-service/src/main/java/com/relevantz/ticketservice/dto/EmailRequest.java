package com.relevantz.ticketservice.dto;

public class EmailRequest {
    private String to;
    private String subject;
    private String body;

    // NOTE: mail-service's MailRequest deserializes this field as "htmlBody"
    // (see mail-service MailController javadoc: {"to","subject","body","htmlBody"}).
    // The JSON key MUST be "htmlBody" or mail-service silently defaults it to
    // false and sends everything as plain text, even for HTML emails.
    private boolean htmlBody;

    public EmailRequest() {}
    public EmailRequest(String to, String subject, String body, boolean htmlBody) {
        this.to = to; this.subject = subject; this.body = body; this.htmlBody = htmlBody;
    }
    public String getTo()             { return to; }
    public void setTo(String v)       { this.to = v; }
    public String getSubject()        { return subject; }
    public void setSubject(String v)  { this.subject = v; }
    public String getBody()           { return body; }
    public void setBody(String v)     { this.body = v; }
    public boolean isHtmlBody()       { return htmlBody; }
    public void setHtmlBody(boolean v){ this.htmlBody = v; }
}
