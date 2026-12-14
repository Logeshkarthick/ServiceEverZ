package com.rvz.emailticketservice.parser;

import com.rvz.emailticketservice.dto.ParsedEmail;
import jakarta.mail.Message;
import jakarta.mail.Multipart;
import jakarta.mail.Part;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.io.BufferedReader;
import java.io.StringReader;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Arrays;
import java.util.List;

/**
 * Parses a raw Jakarta Mail Message into ParsedEmail.
 *
 * SUBJECT FORMAT:  Category|SubCategory|FullName
 *
 * BODY FORMAT (each line):
 *   EmployeeId       : 1001
 *   Project          : ServiceEverZ
 *   Item             : Laptop Replacement
 *   Priority         : HIGH
 *   Location         : Chennai - Block A, Floor 2
 *   MobileNumber     : 9876543210
 *   Asset            : LPT-00234          (optional)
 *   AccessRequiredTill: 2026-06-30        (optional)
 *   Description      : Multiline text...
 */
@Component
public class EmailParser {

    private static final Logger log = LoggerFactory.getLogger(EmailParser.class);
    private static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd");
    private static final List<String> ALLOWED_EXTENSIONS =
            Arrays.asList(".jpg", ".jpeg", ".png", ".pdf", ".docx", ".xlsx");

    public ParsedEmail parse(Message message) throws Exception {
        ParsedEmail result = new ParsedEmail();

        // Message-ID for deduplication
        String[] ids = message.getHeader("Message-ID");
        result.setMessageId(ids != null && ids.length > 0 ? ids[0] : null);

        // From address
        String from = message.getFrom() != null && message.getFrom().length > 0
                ? message.getFrom()[0].toString() : null;
        // strip "Name <email>" → just email
        if (from != null && from.contains("<")) {
            from = from.substring(from.indexOf('<') + 1, from.lastIndexOf('>'));
        }
        result.setFromAddress(from);

        // Subject → Category|SubCategory|FullName
        String subject = message.getSubject();
        result.setRawSubject(subject);
        parseSubject(subject, result);

        // Body text
        String bodyText = extractText(message);
        parseBody(bodyText, result);

        // Attachments
        extractAttachments(message, result);

        log.info("Parsed email: from={}, subject={}, category={}, subCategory={}, name={}",
                result.getFromAddress(), subject,
                result.getCategory(), result.getSubCategory(), result.getRequesterName());
        return result;
    }

    // ── Subject: Category|SubCategory|FullName ────────────────────────────────
//    private void parseSubject(String subject, ParsedEmail result) {
//        if (subject == null || subject.isBlank()) return;
//        String[] parts = subject.split("\\|", 3);
//        if (parts.length >= 1) result.setCategory(parts[0].trim());
//        if (parts.length >= 2) result.setSubCategory(parts[1].trim());
//        if (parts.length >= 3) result.setRequesterName(parts[2].trim());
//    }
    private void parseSubject(String subject, ParsedEmail result) {
        if (subject == null || subject.isBlank()) return;
        // Drop leading "Re:" / "Fwd:" so a replied/forwarded ticket mail still parses
        subject = subject.trim().replaceFirst("(?i)^((re|fwd?|fw)\\s*:\\s*)+", "");
        // Normalize: collapse extra spaces around pipe separators
        String normalized = subject.trim().replaceAll("\\s*\\|\\s*", "|");
        String[] parts = normalized.split("\\|", 3);
        // Category and SubCategory stored as-is (trimmed); matching in service is equalsIgnoreCase
        if (parts.length >= 1) result.setCategory(parts[0].trim());
        if (parts.length >= 2) result.setSubCategory(parts[1].trim());
        if (parts.length >= 3) result.setRequesterName(parts[2].trim());
    }

    // ── Body: key : value lines + Description (multiline) ────────────────────
    private void parseBody(String body, ParsedEmail result) {
        if (body == null || body.isBlank()) return;
        // Mail clients (Outlook/Gmail) insert non-breaking / zero-width spaces that String.trim()
        // does not remove — they made values like EmployeeId "1001" unreadable.
        body = body.replace('\u00a0', ' ').replace("\u200b", "").replace("\ufeff", "");
        StringBuilder descBuf = new StringBuilder();
        boolean inDescription = false;

        try (BufferedReader br = new BufferedReader(new StringReader(body))) {
            String line;
            while ((line = br.readLine()) != null) {
                String trimmed = line.trim();

                // Once we see "Description:", everything after is description
                if (trimmed.toLowerCase().startsWith("description")) {
                    inDescription = true;
                    String afterColon = afterColon(trimmed);
                    if (!afterColon.isBlank()) descBuf.append(afterColon).append("\n");
                    continue;
                }

//                if (inDescription) {
//                    descBuf.append(line).append("\n");
//                    continue;
//                }
                if (inDescription) {
                    // Stop at email signature markers and quoted reply headers
                    if (trimmed.equals("--")
                            || trimmed.startsWith("On ")   && trimmed.endsWith("wrote:")
                            || trimmed.startsWith("From:") && trimmed.contains("Sent:")
                            || trimmed.startsWith(">")
                            || trimmed.equalsIgnoreCase("regards,")
                            || trimmed.equalsIgnoreCase("thanks,")
                            || trimmed.equalsIgnoreCase("thank you,")) {
                        break; // stop collecting description
                    }
                    descBuf.append(line).append("\n");
                    continue;
                }
                 
                if (trimmed.isEmpty()) continue;

                String key   = key(trimmed).toLowerCase().replace(" ", "").replace("_", "");
                String value = afterColon(trimmed);

                switch (key) {
                    case "employeeid"        -> result.setEmployeeId(value);
                    case "project"           -> result.setProject(value);
                    case "item"              -> result.setItem(value);
                    case "priority"          -> result.setPriority(value.toUpperCase());
                    case "location"          -> result.setLocation(value);
                    case "mobilenumber",
                         "mobile"           -> result.setMobileNumber(value.replaceAll("[\\s\\-()]", ""));              
                    case "accessrequiredtill",
                         "accesstill",
                         "accessdate"       -> {
                        try { result.setAccessRequiredTill(LocalDate.parse(value.trim(), DATE_FMT)); }
                        catch (Exception e) { log.warn("Could not parse AccessRequiredTill: {}", value); }
                    }
                    default -> { /* ignore unknown keys */ }
                }
            }
        } catch (Exception e) {
            log.warn("Body parse error: {}", e.getMessage());
        }

        String desc = descBuf.toString().trim();
        if (!desc.isBlank()) result.setDescription(desc);
    }

    private String key(String line) {
        int colon = line.indexOf(':');
        return colon > 0 ? line.substring(0, colon).trim() : line.trim();
    }

    private String afterColon(String line) {
        int colon = line.indexOf(':');
        return colon >= 0 && colon + 1 < line.length()
                ? line.substring(colon + 1).trim() : "";
    }

    // ── Text extraction ───────────────────────────────────────────────────────
    private String extractText(Part part) throws Exception {
        if (part.isMimeType("text/plain")) {
            return (String) part.getContent();
        }
        if (part.isMimeType("text/html")) {
            String html = (String) part.getContent();
            // Gmail/Outlook HTML puts each line in its own <div>/<p>/<li>/<tr> — turn those into line
            // breaks, otherwise every "Field : value" collapses onto one line and nothing is parsed.
            return html.replaceAll("(?i)<br\\s*/?>", "\n")
                       .replaceAll("(?i)</?(div|p|li|tr|h[1-6]|table|ul|ol)(\\s[^>]*)?>", "\n")
                       .replaceAll("(?s)<style.*?</style>", "")
                       .replaceAll("<[^>]+>", "")
                       .replace("&nbsp;", " ")
                       .replace("&lt;", "<")
                       .replace("&gt;", ">")
                       .replace("&quot;", "\"")
                       .replace("&#39;", "'")
                       .replace("&amp;",  "&");
        }
//        if (part.isMimeType("multipart/*")) {
//            Multipart mp = (Multipart) part.getContent();
//            StringBuilder sb = new StringBuilder();
//            for (int i = 0; i < mp.getCount(); i++) {
//                String t = extractText(mp.getBodyPart(i));
//                if (t != null) sb.append(t).append("\n");
//            }
//            return sb.toString();
//        }
        if (part.isMimeType("multipart/*")) {
            Multipart mp = (Multipart) part.getContent();
            // Prefer plain text part; only fall back to HTML if no plain text found
            String plainText = null;
            String htmlText  = null;
            for (int i = 0; i < mp.getCount(); i++) {
                jakarta.mail.BodyPart bp = mp.getBodyPart(i);
                if (bp.isMimeType("text/plain") && plainText == null) {
                    plainText = extractText(bp);
                } else if (bp.isMimeType("text/html") && htmlText == null) {
                    htmlText = extractText(bp);
                } else if (bp.isMimeType("multipart/*")) {
                    String nested = extractText(bp);
                    if (nested != null && plainText == null) plainText = nested;
                }
            }
            return plainText != null ? plainText : htmlText;
        }
         
        return null;
    }

    // ── Attachment extraction ─────────────────────────────────────────────────
    private void extractAttachments(Part part, ParsedEmail result) throws Exception {
        if (part.isMimeType("multipart/*")) {
            Multipart mp = (Multipart) part.getContent();
            for (int i = 0; i < mp.getCount(); i++) {
                extractAttachments(mp.getBodyPart(i), result);
            }
        } else {
            String disposition = part.getDisposition();
            String filename    = part.getFileName();
            if (filename != null && (Part.ATTACHMENT.equalsIgnoreCase(disposition)
                    || Part.INLINE.equalsIgnoreCase(disposition))) {
                String lower = filename.toLowerCase();
                boolean valid = ALLOWED_EXTENSIONS.stream().anyMatch(lower::endsWith);
                if (valid) {
                    byte[] bytes = part.getInputStream().readAllBytes();
                    long size = bytes.length;
                    String contentType = part.getContentType() != null
                            ? part.getContentType().split(";")[0].trim()
                            : "application/octet-stream";
                    result.getAttachments().add(new ParsedEmail.Attachment(filename, size, bytes, contentType));    
            } else {
                    log.debug("Skipping unsupported attachment: {}", filename);
                }
            }
        }
    }
}