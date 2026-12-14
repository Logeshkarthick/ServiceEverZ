package com.serviceeverz.emailservice.service;

import jakarta.mail.internet.MimeMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Service;

import com.serviceeverz.emailservice.event.EmailEvent;

@Service
public class EmailService {
	/** Footer for the account mails (welcome / temporary password). */
	private static final String AUTOMATED_FOOTER_HTML =
			"<hr style='border:none;border-top:1px solid #ddd;margin-top:20px'/>"
			+ "<p style='color:#666;font-size:12px'>This is an automated email. Please do not reply.<br/>"
			+ "Thank you,<br/>ServiceEverZ team</p>";

	private final JavaMailSender mailSender;

	public EmailService(JavaMailSender mailSender) {
		this.mailSender = mailSender;
	}

	/**
	 * Generic send used by the Kafka email-automation consumer for every
	 * ticket-lifecycle / approval-workflow event (ticket created, assigned,
	 * resolved, closed, L1/L2/resource-owner approved, reminders, etc.).
	 * Subject/body are built by the publishing service; this method just
	 * delivers them.
	 */
	public void sendEventEmail(EmailEvent event) {
		try {
			MimeMessage msg = mailSender.createMimeMessage();
			MimeMessageHelper helper = new MimeMessageHelper(msg, true, "UTF-8");

			helper.setTo(event.getTo());
			helper.setSubject(event.getSubject() != null ? event.getSubject() : "ServiceEverZ Notification");
			helper.setText(event.getBody() != null ? event.getBody() : "", event.isHtmlBody());

			mailSender.send(msg);
		} catch (Exception e) {
			// Rethrow (unchecked) so the Kafka error handler can retry / route
			// to the dead-letter topic instead of the email being lost silently.
			throw new RuntimeException("Failed to send email event " + event.getEventType() + " to " + event.getTo(),
					e);
		}
	}

	public void sendOtp(String to, String otp) {
	    try {
	        MimeMessage msg = mailSender.createMimeMessage();
	        MimeMessageHelper helper = new MimeMessageHelper(msg, true, "UTF-8");

	        helper.setTo(to);
	        helper.setSubject("ServiceEverZ OTP Verification");

	        helper.setText(
	                "<h3>Your OTP</h3><p>OTP: <b>" + otp + "</b></p>" +
	                "<p>Expires in 5 minutes</p>",
	                true
	        );

	        mailSender.send(msg);
	    } catch (Exception e) {
	        throw new RuntimeException(e);
	    }
	}
	
	public void sendTempPassword(String to, String tempPw, String empId) {
		try {
			MimeMessage msg = mailSender.createMimeMessage();
			MimeMessageHelper helper = new MimeMessageHelper(msg, true, "UTF-8");
			helper.setTo(to);
			helper.setSubject("ServiceEverZ - Temporary Password");
			helper.setText("<html><body><h3>Welcome to ServiceEverZ</h3><p>Employee ID: " + empId
					+ "</p><p>Temporary Password: <b>" + tempPw
					+ "</b></p><p>Please change it on first login.</p>"
					+ AUTOMATED_FOOTER_HTML + "</body></html>", true);
			mailSender.send(msg);
		} catch (Exception e) {
			throw new RuntimeException(e);
		}
	}

	public void sendWelcomeEmail(String to, String firstName, String lastName, String designationName) {
		try {
			MimeMessage msg = mailSender.createMimeMessage();
			MimeMessageHelper helper = new MimeMessageHelper(msg, true, "UTF-8");
			helper.setTo(to);
			helper.setSubject("Welcome to ServiceEverZ 360!");

			String fullName = ((firstName == null ? "" : firstName) + " "
					+ (lastName == null ? "" : lastName)).trim();
			String roleLine = (designationName == null || designationName.isBlank())
					? ""
					: "<p>Your designation: <b>" + designationName + "</b></p>";

			helper.setText(
					"<html><body>"
							+ "<h3>Welcome to ServiceEverZ 360, " + (fullName.isBlank() ? "there" : fullName) + "!</h3>"
							+ "<p>Your account has been created successfully.</p>"
							+ roleLine
							+ "<p>Check your inbox for a separate email with your temporary login password.</p>"
							+ AUTOMATED_FOOTER_HTML
							+ "</body></html>",
					true
			);
			mailSender.send(msg);
		} catch (Exception e) {
			throw new RuntimeException(e);
		}
	}
}