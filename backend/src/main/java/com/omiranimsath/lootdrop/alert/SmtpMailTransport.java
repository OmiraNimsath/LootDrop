package com.omiranimsath.lootdrop.alert;

import jakarta.mail.MessagingException;
import jakarta.mail.internet.MimeMessage;
import org.springframework.mail.MailException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;

/** Email over SMTP. Locally this goes to Mailpit, which shows the emails on a web page. */
class SmtpMailTransport implements MailTransport {

    private final JavaMailSender mail;
    private final String from;

    SmtpMailTransport(JavaMailSender mail, String from) {
        this.mail = mail;
        this.from = from;
    }

    @Override
    public void send(String to, String subject, String text, String html) {
        try {
            MimeMessage message = mail.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(message, true, "UTF-8");
            helper.setFrom(from);
            helper.setTo(to);
            helper.setSubject(subject);
            helper.setText(text, html);
            mail.send(message);
        } catch (MessagingException | MailException e) {
            throw new DeliveryException("SMTP send failed: " + e.getMessage(), false, e);
        }
    }
}
