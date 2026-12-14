package com.relevantz.ticketservice.service;

import com.relevantz.ticketservice.config.AckImapProperties;
import com.relevantz.ticketservice.model.ProcessedAckEmail;
import com.relevantz.ticketservice.repository.ProcessedAckEmailRepository;
import jakarta.mail.Folder;
import jakarta.mail.Message;
import jakarta.mail.Session;
import jakarta.mail.Store;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.Properties;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Polls the shared Gmail inbox for "Acknowledge" reply emails and applies
 * them — no web link is ever opened by the user for this flow. The email
 * button is a mailto: link; the user's own mail app sends a short reply,
 * and this poller picks it up and flips the ticket to RESOLVED.
 *
 * Subject format sent in the mailto link: "TICKET-ACK <token>"
 * Uses Message-ID based dedup (DB-backed) — never the Gmail SEEN flag,
 * per the lesson already learned in email-ticket-service.
 */
@Service
public class AckEmailPollService {

    private static final Logger log = LoggerFactory.getLogger(AckEmailPollService.class);

    private static final Pattern ACK_SUBJECT_PATTERN =
            Pattern.compile("TICKET-ACK\\s+([a-fA-F0-9\\-]{36})");

    private final AckImapProperties imapProperties;
    private final ProcessedAckEmailRepository processedRepo;
    private final OurTicketService ticketService;

    public AckEmailPollService(AckImapProperties imapProperties,
                                ProcessedAckEmailRepository processedRepo,
                                OurTicketService ticketService) {
        this.imapProperties = imapProperties;
        this.processedRepo = processedRepo;
        this.ticketService = ticketService;
    }

    public void pollForAcknowledgements() {
        Store store = null;
        Folder folder = null;
        try {
            Properties props = new Properties();
            props.put("mail.store.protocol", "imaps");
            props.put("mail.imaps.host", imapProperties.getHost());
            props.put("mail.imaps.port", String.valueOf(imapProperties.getPort()));
            props.put("mail.imaps.ssl.enable", "true");
            // Never mark messages SEEN just by reading them — dedup is DB-based
            props.put("mail.imap.peek", "true");
            props.put("mail.imaps.peek", "true");

            Session session = Session.getInstance(props);
            store = session.getStore("imaps");
            store.connect(imapProperties.getHost(), imapProperties.getUsername(), imapProperties.getPassword());

            folder = store.getFolder(imapProperties.getFolder());
            folder.open(Folder.READ_WRITE);

            Message[] messages = folder.getMessages();
            int processed = 0;

            for (Message msg : messages) {
                try {
                    String subject = msg.getSubject();
                    if (subject == null) continue;

                    Matcher m = ACK_SUBJECT_PATTERN.matcher(subject);
                    if (!m.find()) continue; // not an acknowledgment reply — ignore

                    String token = m.group(1);

                    String[] messageIds = msg.getHeader("Message-ID");
                    String messageId = (messageIds != null && messageIds.length > 0) ? messageIds[0] : null;

                    if (messageId != null && processedRepo.existsByMessageId(messageId)) {
                        log.debug("Ack email already processed, messageId={}", messageId);
                        continue;
                    }

                    try {
                        ticketService.acknowledgeByToken(token);
                        log.info("Ticket acknowledged via email reply. token={}", token);
                    } catch (Exception ex) {
                        // e.g. token already used / ticket not in PENDING_USER_ACK — safe to ignore, just don't retry it
                        log.warn("Could not apply acknowledgment for token={}: {}", token, ex.getMessage());
                    }

                    if (messageId != null) {
                        processedRepo.save(new ProcessedAckEmail(messageId));
                    }
                    processed++;

                } catch (Exception ex) {
                    log.warn("Failed to process ack message #{}: {}", msg.getMessageNumber(), ex.getMessage());
                }
            }

            if (processed > 0) {
                log.info("Ack IMAP poll complete — processed {} acknowledgment reply email(s)", processed);
            }

        } catch (Exception ex) {
            log.error("Ack IMAP poll failed: {}", ex.getMessage(), ex);
        } finally {
            try { if (folder != null && folder.isOpen()) folder.close(false); } catch (Exception ignored) {}
            try { if (store != null && store.isConnected()) store.close(); } catch (Exception ignored) {}
        }
    }
}
