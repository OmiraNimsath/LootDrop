package com.omiranimsath.lootdrop.alert;

/** Sends one email. SMTP locally (Mailpit), Amazon SES on AWS. */
public interface MailTransport {

    /** @throws DeliveryException if the email could not be handed over */
    void send(String to, String subject, String text, String html);
}
